package local.loop;

import java.io.*;


final class LegacyCheck {
    // Compare in bounded memory even when the provider returns partial reads.
    static boolean identical(InputStream a,InputStream b)throws IOException{
        byte[] x=new byte[65536],y=new byte[x.length];
        DataInputStream source=new DataInputStream(b);
        boolean any=false;
        for(int n;(n=a.read(x))!=-1;){
            if(n==0)continue;
            any=true;
            try{source.readFully(y,0,n);}catch(EOFException shortFile){return false;}
            for(int i=0;i<n;i++)if(x[i]!=y[i])return false;
        }
        return any && source.read()==-1;
    }
}