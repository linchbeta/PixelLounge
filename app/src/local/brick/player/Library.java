// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.security.MessageDigest;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

/** Content-addressed ROMs. Only a fully checked manifest becomes current. */
final class Library {
    final File root,archive;
    private final File library,current;
    private final Map<String,Entry> catalog=new LinkedHashMap<>();
    private static final int MAX_INDEX=1024*1024;
    static final class Entry {
        final Main.Game game;
        final long bytes;
        final String sha;
        Entry(String line)throws IOException{
            String[] f=line.split("\t",-1);
            if(f.length!=5||!f[0].matches("FC|GB|GBC|GBA|PCE")||!f[1].matches("[0-9a-f]{64}")||
               !f[2].matches("[1-9][0-9]{0,8}")||f[3].trim().isEmpty()||f[3].length()>100||f[4].length()>40||
               (f[3]+f[4]).matches(".*[\\p{Cc}\\p{Cf}].*"))throw new IOException("无效的目录条目");
            sha=f[1];bytes=Long.parseLong(f[2]);if(bytes>67108864)throw new IOException("单个文件超过 64 MiB");
            Main.Game g=game=new Main.Game();
            g.sys=f[0];g.artCode=f[0].toLowerCase(Locale.ROOT);g.id=g.sys+"_"+sha;
            g.title=f[3].trim();g.tag=f[4].trim();
            g.core=g.sys.equals("FC")?"fceumm":g.sys.equals("PCE")?"geargrafx":"mgba";
            g.rom="games/"+g.sys+"/"+sha+"."+(g.sys.equals("FC")?"nes":g.artCode);
        }
    }
    Library(Context context)throws IOException{
        File[] dirs=context.getExternalMediaDirs();
        root=Engine.mkdir(dirs.length>0&&dirs[0]!=null?dirs[0]:context.getFilesDir());
        archive=new File(root,"PixelLounge.zip");
        library=Engine.mkdir(new File(context.getFilesDir(),"library-v1"));
        current=new File(library,"library.tsv");
        if(current.isFile()&&current.length()<=MAX_INDEX)try{
            catalog.putAll(parse(Files.readAllBytes(current.toPath())));
        }catch(IOException ignored){catalog.clear();}
    }
    List<Main.Game> games(){
        ArrayList<Main.Game> items=new ArrayList<>();
        for(Entry entry:catalog.values())items.add(entry.game);
        return items;
    }
    boolean complete(){
        for(Entry e:catalog.values())if(new File(library,e.game.rom).length()!=e.bytes)return false;
        return !catalog.isEmpty();
    }
    File game(String path)throws IOException{
        Entry e=catalog.get(path);
        if(e==null||new File(library,path).length()!=e.bytes)throw new IOException("游戏文件不完整");
        return new File(library,path);
    }
    static Map<String,Entry> parse(byte[] data)throws IOException{
        Map<String,Entry> result=new LinkedHashMap<>();
        BufferedReader reader=new BufferedReader(new InputStreamReader(new ByteArrayInputStream(data),StandardCharsets.UTF_8.newDecoder()));
        if(!"PixelLounge-v1".equals(reader.readLine()))throw new IOException("缺少 PixelLounge-v1 文件头");
        long size=0;String line;
        while((line=reader.readLine())!=null){
            Entry e=new Entry(line);size+=e.bytes;
            if(result.put(e.game.rom,e)!=null||result.size()>3000||size>8L*1024*1024*1024)
                throw new IOException("目录重复或超出容量");
        }
        if(result.isEmpty())throw new IOException("游戏目录为空");
        return result;
    }
    interface Progress {void show(int n,int t);}
    static String hex(byte[] bytes){
        StringBuilder result=new StringBuilder();
        for(byte b:bytes)result.append(Character.forDigit((b>>4)&15,16)).append(Character.forDigit(b&15,16));
        return result.toString();
    }
    void unpack(InputStream input,Progress progress)throws Exception{
        if(input==null)throw new IOException("无法打开文件");
        List<File> created=new ArrayList<>();
        File tmp=new File(library,"import.part");boolean success=false;
        try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(input,131072))){
            ZipEntry first=z.getNextEntry();
            if(first==null||!"library.tsv".equals(first.getName()))throw new IOException("请用 pack.py 生成游戏包");
            byte[] buf=new byte[65536];int n;
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            while((n=z.read(buf))!=-1){
                if(bytes.size()+n>MAX_INDEX)throw new IOException("目录太大");
                bytes.write(buf,0,n);
            }
            byte[] index=bytes.toByteArray();Map<String,Entry> expected=parse(index);
            Set<String> seen=new HashSet<>();
            ZipEntry item;
            while((item=z.getNextEntry())!=null){
                Entry e=expected.get(item.getName());
                if(e==null||!seen.add(item.getName()))throw new IOException("未知或重复的文件");
                File dest=new File(library,e.game.rom);Engine.mkdir(dest.getParentFile());
                MessageDigest md=MessageDigest.getInstance("SHA-256");long length=0;
                try(OutputStream file=new BufferedOutputStream(new FileOutputStream(tmp))){
                    while((n=z.read(buf))!=-1){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                        if((length+=n)>e.bytes)throw new IOException("大小不符");
                        md.update(buf,0,n);file.write(buf,0,n);
                    }
                }
                if(length!=e.bytes||!e.sha.equals(hex(md.digest())))throw new IOException("内容校验失败");
                boolean existed=dest.exists();
                Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                if(!existed)created.add(dest);
                progress.show(seen.size(),expected.size());
            }
            if(seen.size()!=expected.size())throw new IOException("游戏包缺少文件");
            Files.write(tmp.toPath(),index);
            Files.move(tmp.toPath(),current.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            success=true;
            for(String old:catalog.keySet())if(!expected.containsKey(old))new File(library,old).delete();
            catalog.clear();catalog.putAll(expected);
        }finally{tmp.delete();if(!success)for(File f:created)f.delete();}
    }
}
