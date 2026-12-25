package local.loop;

import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;

final class Sources {
    final Context app;
    final SharedPreferences prefs;
    final ContentResolver resolver;
    Sources(Context context){
        app=context.getApplicationContext();
        prefs=app.getSharedPreferences("data",0);
        resolver=app.getContentResolver();
    }
    boolean persist(Uri uri){
        if(!"content".equals(uri.getScheme()))return false;
        Uri grant=uri;
        if(DocumentsContract.isTreeUri(uri))
            grant=DocumentsContract.buildTreeDocumentUri(uri.getAuthority(),DocumentsContract.getTreeDocumentId(uri));
        for(UriPermission p:resolver.getPersistedUriPermissions())
            if(p.isReadPermission() && grant.equals(p.getUri()))return true;
        try{
            resolver.takePersistableUriPermission(grant,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return true;
        }catch(SecurityException bad){return false;}
    }
    String audio(String id){return prefs.getString("audio:"+id,null);}
    File legacy(String id){return new File(app.getFilesDir(),id);}
    boolean hasSub(String id){
        return prefs.contains("sub:"+id)||legacy(id+".sub").isFile();
    }
    InputStream subtitle(String id)throws IOException{
        String ref=prefs.getString("sub:"+id,null);
        return ref==null?app.openFileInput(id+".sub"):resolver.openInputStream(Uri.parse(ref));
    }
    boolean linkAudio(String id,Uri uri)throws IOException{
        if(!persist(uri))return false;
        File old=legacy(id);
        try(InputStream in=resolver.openInputStream(uri)){
            if(in==null)return false;
            if(old.exists()){
                try(InputStream local=new FileInputStream(old)){
                    if(!LegacyCheck.identical(local,in))return false;
                }
            }else if(in.read()==-1)return false;
        }
        if(!prefs.edit().putString("audio:"+id,uri.toString()).remove("bad:"+id).commit())return false;
        return !old.exists() || app.deleteFile(id);
    }
    void linkSubtitle(String id,Uri uri,boolean checkOld)throws IOException{
        if(!persist(uri))throw new IOException();
        String data=Subtitles.read(resolver.openInputStream(uri));
        if(new Subtitles(data).lines.isEmpty())throw new IOException();
        String name=id+".sub";
        if(checkOld && legacy(name).exists() && !data.equals(Subtitles.read(app.openFileInput(name))))return;
        if(!prefs.edit().putString("sub:"+id,uri.toString()).commit())throw new IOException();
        if(legacy(name).exists())app.deleteFile(name);
    }
    void removeSub(String id){
        prefs.edit().remove("sub:"+id).apply();
        app.deleteFile(id+".sub");
    }
    void forget(String id){
        prefs.edit().remove("audio:"+id).remove("bad:"+id).apply();
        removeSub(id);
        app.deleteFile(id);
    }
}