package local.brick.player;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

public class QuickStatesTest {
    static void check(boolean a){if(!a)throw new AssertionError();}
    static byte[] fake(int value)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(bytes);
        d.writeBytes("RASTATE");d.writeByte(1);d.writeBytes("MEM ");
        d.writeInt(Integer.reverseBytes(5));d.writeLong(value);
        d.writeBytes("END ");d.writeInt(0);
        return bytes.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        File files=new File(args[0]);
        QuickStates a=new QuickStates(files,"FC_a","FC/a.nes");
        QuickStates b=new QuickStates(files,"GB_a","GB/a.gb");
        check(a.latest()==-1);
        File dir=new File(a.prepare(-1)),work=new File(dir,"a.state"),resume=new File(dir,"a.state.auto");
        Files.write(work.toPath(),Arrays.copyOf(fake(1),24));
        check(!QuickStates.complete(work));
        for(int i=0;i<4;i++){
            a.beforeSave();Files.write(work.toPath(),fake(i));
            Files.write(new File(work+".png").toPath(),new byte[]{42});
            check(a.publish(i));check(a.latest()==i);check(b.latest()==-1);
        }
        // A controller refresh must not replace a user's manual or exit slot.
        check(!a.pendingPads());
        a.beforeSave();Files.write(work.toPath(),fake(17));
        Files.write(new File(work+".png").toPath(),new byte[]{17});
        check(a.publish(QuickStates.REASSIGN));
        check(a.pendingPads()&&!b.pendingPads()&&a.latest()==QuickStates.EXIT);
        a.prepare(QuickStates.REASSIGN);
        check(Arrays.equals(Files.readAllBytes(resume.toPath()),fake(17)));
        a.clearPads();
        check(!a.pendingPads()&&!a.image(QuickStates.REASSIGN).exists());
        for(int i=0;i<4;i++){
            a.prepare(i);check(Arrays.equals(Files.readAllBytes(resume.toPath()),fake(i)));
            a.forLoad(i);check(Arrays.equals(Files.readAllBytes(work.toPath()),fake(i)));
            a.prepare(-1);check(!resume.exists());check(a.time(i)!=0);
        }
        Files.write(work.toPath(),fake(42));check(!a.publish(0));check(!a.image(0).exists());
        a.prepare(0);check(Arrays.equals(Files.readAllBytes(resume.toPath()),fake(42)));
        a.prepare(3);check(Arrays.equals(Files.readAllBytes(resume.toPath()),fake(3)));
        try{a.prepare(9);throw new AssertionError();}catch(IllegalArgumentException expected){}
        try{new QuickStates(files,"../","a.nes");throw new AssertionError();}catch(IllegalArgumentException expected){}
        File backups=new File(files,"backup");
        File zip=a.backup(backups,3);
        a.remove(backups,3);check(a.time(3)==0);check(a.time(0)>0);
        check(a.backups(backups,3).length==2);
        a.restore(backups,3,zip);a.prepare(3);
        check(Arrays.equals(Files.readAllBytes(resume.toPath()),fake(3)));
        try{b.restore(backups,3,zip);throw new AssertionError();}catch(IOException expected){}
        Files.write(zip.toPath(),new byte[]{1,2,3});
        try{a.restore(backups,3,zip);throw new AssertionError();}catch(IOException expected){}
        a.prepare(3);check(Arrays.equals(Files.readAllBytes(resume.toPath()),fake(3)));
        System.out.println("OK: slot isolation, thumbnails, fresh start, backup, delete, restore and damaged ZIP.");
    }
}
