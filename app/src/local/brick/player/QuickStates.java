// SPDX-License-Identifier: GPL-3.0-or-later
package local.brick.player;

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;

/** Private snapshots independent of game SRAM. Never let a core write into a published slot. */
public final class QuickStates {
    public static final int EXIT=3, COUNT=4;
    // A scratch snapshot for refreshing native controller ports. Excluded
    // from latest(), regular slot selection, backup and save-on-exit.
    public static final int REASSIGN=4;
    private final File dir;
    private final File work;
    public QuickStates(File files,String id,String rom){
        if(!id.matches("[A-Za-z0-9_-]+"))throw new IllegalArgumentException("Game id");
        dir=new File(new File(files,"quick-v1"),id);
        String base=new File(rom).getName();
        work=new File(dir,base.substring(0,base.lastIndexOf('.'))+".state");
    }
    private File slot(int n){
        if(n==REASSIGN)return new File(dir,"pads.resume");
        if(n<0||n>=COUNT)throw new IllegalArgumentException("Slot");
        return new File(dir,"slot-"+n+".bin");
    }
    public static String label(int n){return n==REASSIGN?"手柄重连暂存":n==EXIT?"退出存档":"存档 0"+(n+1);}
    public long time(int n){File f=slot(n);return f.length()>0?f.lastModified():0;}
    public boolean pendingPads(){return complete(slot(REASSIGN));}
    public void clearPads(){slot(REASSIGN).delete();image(REASSIGN).delete();}
    public String stamp(int n){
        long t=time(n);
        return t==0?"空位":new SimpleDateFormat("MM/dd  HH:mm",Locale.ROOT).format(new Date(t));
    }
    public int latest(){
        int pick=-1;long max=0;
        for(int i=0;i<COUNT;i++){long t=time(i);if(t>max){pick=i;max=t;}}
        return pick;
    }
    public File image(int n){return new File(slot(n)+".png");}
    private static void transfer(InputStream src,OutputStream dst,long max)throws IOException{
        byte[] b=new byte[65536];int n;
        while((n=src.read(b))!=-1){
            if((max-=n)<0)throw new IOException("备份文件超出限制");
            dst.write(b,0,n);
        }
    }
    private static void add(ZipOutputStream z,File f,String name,long limit)throws IOException{
        z.putNextEntry(new ZipEntry(name));
        try(InputStream src=new FileInputStream(f)){transfer(src,z,limit);}
        z.closeEntry();
    }
    public File[] backups(File root,int n){
        File[] files=new File(root,dir.getName()).listFiles(f->f.isFile()&&f.getName().matches("slot-"+n+"-[0-9]+\\.zip"));
        if(files==null)return new File[0];
        Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        return files;
    }
    private String path(int n){return "PixelLounge-v1/"+dir.getName()+"/"+n+"/";}
    public File backup(File root,int n)throws IOException{
        if(!complete(slot(n)))throw new IOException("存档为空或已损坏");
        File folder=new File(root,dir.getName());
        if(!folder.isDirectory()&&!folder.mkdirs()&&!folder.isDirectory())throw new IOException("无法创建备份目录");
        File temp=File.createTempFile(".backup-",".part",folder);
        File dest=new File(folder,"slot-"+n+"-"+System.currentTimeMillis()+".zip");
        try{
            try(FileOutputStream out=new FileOutputStream(temp);
                ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(out))){
                add(z,slot(n),path(n)+"state",64L<<20);
                if(image(n).length()>0)add(z,image(n),path(n)+"frame.png",8L<<20);
                z.finish();z.flush();out.getFD().sync();
            }
            // Read back before reporting success or allowing a delete.
            try(ZipInputStream z=new ZipInputStream(new FileInputStream(temp));
                InputStream original=new BufferedInputStream(new FileInputStream(slot(n)))){
                if(!z.getNextEntry().getName().equals(path(n)+"state"))throw new IOException();
                byte[] b=new byte[32768],c=new byte[b.length];int count;
                DataInputStream input=new DataInputStream(original);
                while((count=z.read(b))!=-1){
                    input.readFully(c,0,count);
                    for(int i=0;i<count;i++)if(b[i]!=c[i])throw new IOException("备份校验失败");
                }
                if(input.read()!=-1)throw new IOException("备份不完整");
            }
            Files.move(temp.toPath(),dest.toPath());
            return dest;
        }finally{temp.delete();}
    }
    public void remove(File root,int n)throws IOException{
        backup(root,n);
        Files.delete(slot(n).toPath());image(n).delete();
    }
    public void restore(File root,int n,File archive)throws IOException{
        if(!Arrays.asList(backups(root,n)).contains(archive))throw new IOException("未找到对应备份");
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("无法创建存档目录");
        File tmp=File.createTempFile("restore-",".part",dir),png=new File(tmp+".png");
        try{
            try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(new FileInputStream(archive)))){
                ZipEntry e=z.getNextEntry();
                if(e==null||!path(n).concat("state").equals(e.getName()))throw new IOException("游戏或位置不匹配");
                try(OutputStream dst=new FileOutputStream(tmp)){transfer(z,dst,64L<<20);}
                if(!complete(tmp))throw new IOException("无效的存档");
                e=z.getNextEntry();
                if(e!=null){
                    if(!path(n).concat("frame.png").equals(e.getName()))throw new IOException("无效的截图");
                    try(OutputStream dst=new FileOutputStream(png)){transfer(z,dst,8L<<20);}
                    if(z.getNextEntry()!=null)throw new IOException("无效的备份");
                }
            }
            if(time(n)>0)backup(root,n);
            replace(tmp,slot(n));image(n).delete();
            if(png.length()>0)replace(png,image(n));
        }finally{tmp.delete();png.delete();}
    }
    private File thumbnail(){return new File(work+".png");}
    private static void replace(File from,File to)throws IOException{
        Files.move(from.toPath(),to.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    private static void copy(File from,File to)throws IOException{
        if(!complete(from))throw new IOException("存档不完整");
        File tmp=new File(to+".writing");
        try{
            Files.copy(from.toPath(),tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
            if(tmp.length()!=from.length())throw new IOException("存档复制失败");
            replace(tmp,to);
        }finally{tmp.delete();}
    }
    public String prepare(int n)throws IOException{
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("无法创建存档目录");
        File resume=new File(work+".auto");
        if(n>=0)copy(slot(n),resume);
        else Files.deleteIfExists(resume.toPath());
        return dir.getAbsolutePath();
    }
    public void forLoad(int n)throws IOException{copy(slot(n),work);}
    public void beforeSave()throws IOException{
        Files.deleteIfExists(work.toPath());
        Files.deleteIfExists(thumbnail().toPath());
        if(dir.getUsableSpace()<16L*1024*1024)throw new IOException("剩余空间不足");
    }
    // The bundled RetroArch writes uncompressed RASTATE blocks, aligned to eight bytes.
    // Wait for the final END block; seeing a non-empty file is not a completed save.
    static boolean complete(File f){
        if(f.length()<32)return false;
        try(RandomAccessFile in=new RandomAccessFile(f,"r")){
            if((in.readLong()>>>8)!=0x52415354415445L)return false;
            boolean memory=false;
            while(in.getFilePointer()+8<=in.length()){
                int type=in.readInt();
                long size=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
                if(type==0x454e4420||type==0x454e4400)return memory&&size==0;
                if(type==0x4d454d20||type==0x4d454d00)memory=size!=0;
                in.seek(in.getFilePointer()+((size+7)&~7L));
            }
        }catch(IOException ignored){}
        return false;
    }
    public boolean publish(int n)throws IOException,InterruptedException{
        long limit=System.nanoTime()+4500000000L;
        while(!complete(work)){
            if(System.nanoTime()>=limit)throw new IOException("存档未写完，请重试");
            Thread.sleep(55);
        }
        // The core writes its thumbnail separately. Never pair a new save with an old image.
        File png=thumbnail();
        for(int j=0;j<18&&png.length()==0;j++)Thread.sleep(40);
        Thread.sleep(100);
        try(RandomAccessFile in=new RandomAccessFile(work,"rw")){in.getFD().sync();}
        replace(work,slot(n));
        try{
            Files.deleteIfExists(image(n).toPath());
            if(png.length()>0)replace(png,image(n));
        }catch(IOException ignored){return false;}
        return image(n).length()>0;
    }
}
