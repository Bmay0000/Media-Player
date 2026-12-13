package com.mylibrary.tv;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

final class Library extends SQLiteOpenHelper {
    final Context ctx; final File artwork; String lastArtIssue="",lastMatchIssue="";
    Library(Context c){super(c,"library.db",null,1);ctx=c.getApplicationContext();artwork=new File(ctx.getFilesDir(),"artwork");artwork.mkdirs();setWriteAheadLoggingEnabled(true);}
    @Override public void onCreate(SQLiteDatabase d){
        d.execSQL("CREATE TABLE sources(id TEXT PRIMARY KEY,label TEXT NOT NULL,kind TEXT NOT NULL)");
        d.execSQL("CREATE TABLE files(uri TEXT PRIMARY KEY,source TEXT NOT NULL,name TEXT,bytes INTEGER,modified INTEGER,match_key TEXT,title TEXT,year TEXT,tv INTEGER,season INTEGER,episode INTEGER,added INTEGER,available INTEGER DEFAULT 1,position INTEGER DEFAULT 0,duration INTEGER DEFAULT 0,watched INTEGER DEFAULT 0,last_played INTEGER DEFAULT 0)");
        d.execSQL("CREATE INDEX files_source ON files(source)");d.execSQL("CREATE INDEX files_key ON files(match_key,season,episode)");
        d.execSQL("CREATE TABLE matches(key TEXT PRIMARY KEY,tmdb INTEGER DEFAULT 0,title TEXT,year TEXT,overview TEXT,poster TEXT,backdrop TEXT,genres TEXT,rating TEXT,status TEXT,manual INTEGER DEFAULT 0)");
        d.execSQL("CREATE TABLE favorites(key TEXT PRIMARY KEY)");d.execSQL("CREATE TABLE seasons(key TEXT PRIMARY KEY,json TEXT)");
    }
    @Override public void onUpgrade(SQLiteDatabase d,int old,int n){}
    static class Source {String id,label,kind;Source(String i,String l,String k){id=i;label=l;kind=k;}}
    static class Item {String uri,source,name,key,title,year,overview,poster,backdrop,genres,rating,status;int tmdb,season,episode; boolean tv,favorite,available,watched;long position,duration,added,lastPlayed;}
    List<Source> sources(){List<Source>a=new ArrayList<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT id,label,kind FROM sources ORDER BY label",null)){while(c.moveToNext())a.add(new Source(c.getString(0),c.getString(1),c.getString(2)));}return a;}
    void source(String id,String label,String kind){ContentValues v=new ContentValues();v.put("id",id);v.put("label",label);v.put("kind",kind);getWritableDatabase().insertWithOnConflict("sources",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
    void removeSource(String id){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{d.delete("files","source=?",new String[]{id});d.delete("sources","id=?",new String[]{id});d.setTransactionSuccessful();}finally{d.endTransaction();}}
    static String str(Cursor c,int i){String s=c.getString(i);return s==null?"":s;}
    static final String SELECT="SELECT f.uri,f.source,f.name,f.match_key,COALESCE(NULLIF(m.title,''),f.title),COALESCE(NULLIF(m.year,''),f.year),COALESCE(m.overview,''),COALESCE(m.poster,''),COALESCE(m.backdrop,''),COALESCE(m.genres,''),COALESCE(m.rating,''),COALESCE(m.status,''),COALESCE(m.tmdb,0),f.season,f.episode,f.tv,CASE WHEN fav.key IS NULL THEN 0 ELSE 1 END,f.available,f.position,f.duration,f.watched,f.added,f.last_played FROM files f LEFT JOIN matches m ON f.match_key=m.key LEFT JOIN favorites fav ON f.match_key=fav.key ";
    List<Item> query(String where,String[] args,String order,int limit){List<Item>a=new ArrayList<>();try(Cursor c=getReadableDatabase().rawQuery(SELECT+(where.isEmpty()?"":" WHERE "+where)+" ORDER BY "+order+(limit>0?" LIMIT "+limit:""),args)){while(c.moveToNext()){Item i=new Item();i.uri=str(c,0);i.source=str(c,1);i.name=str(c,2);i.key=str(c,3);i.title=str(c,4);i.year=str(c,5);i.overview=str(c,6);i.poster=str(c,7);i.backdrop=str(c,8);i.genres=str(c,9);i.rating=str(c,10);i.status=str(c,11);i.tmdb=c.getInt(12);i.season=c.getInt(13);i.episode=c.getInt(14);i.tv=c.getInt(15)!=0;i.favorite=c.getInt(16)!=0;i.available=c.getInt(17)!=0;i.position=c.getLong(18);i.duration=c.getLong(19);i.watched=c.getInt(20)!=0;i.added=c.getLong(21);i.lastPlayed=c.getLong(22);a.add(i);}}return a;}
    List<Item> titles(String filter,String[] args,String order,int max){List<Item>all=query(filter,args,order,0);Set<String>seen=new HashSet<>();List<Item>out=new ArrayList<>();for(Item i:all)if(seen.add(i.key)){out.add(i);if(max>0&&out.size()>=max)break;}return out;}
    Item item(String uri){List<Item> a=query("f.uri=?",new String[]{uri},"f.uri",1);return a.isEmpty()?null:a.get(0);}
    void favorite(String key,boolean value){if(value){ContentValues v=new ContentValues();v.put("key",key);getWritableDatabase().insertWithOnConflict("favorites",null,v,SQLiteDatabase.CONFLICT_IGNORE);}else getWritableDatabase().delete("favorites","key=?",new String[]{key});}
    void progress(String uri,long position,long duration,boolean ended){ContentValues v=new ContentValues();v.put("position",ended?0:Math.max(0,position));v.put("duration",Math.max(0,duration));v.put("watched",ended?1:0);v.put("last_played",System.currentTimeMillis());getWritableDatabase().update("files",v,"uri=?",new String[]{uri});}
    void watched(String uri,boolean value){ContentValues v=new ContentValues();v.put("watched",value?1:0);v.put("position",0);getWritableDatabase().update("files",v,"uri=?",new String[]{uri});}
    static class Found {String uri,name,parent,grand;long size,modified;Found(String u,String n,String p,String g,long s,long m){uri=u;name=n;parent=p;grand=g;size=s;modified=m;}}
    interface Status {void update(String s);}
    void walkRaw(File dir,String parent,String grand,List<Found> out,Set<String>visited,int depth)throws IOException{if(depth>40)return;if(!visited.add(dir.getCanonicalPath()))return;File[] fs=dir.listFiles();if(fs==null)throw new IOException("Cannot read "+dir);for(File f:fs){if(f.getName().startsWith("."))continue;if(f.isDirectory()){if(!f.getCanonicalPath().equals(f.getAbsolutePath()))continue;walkRaw(f,f.getName(),parent,out,visited,depth+1);}else if(NameParser.video(f.getName()))out.add(new Found(Uri.fromFile(f).toString(),f.getName(),parent,grand,f.length(),f.lastModified()));}}
    void walkTree(Uri tree,String id,String parent,String grand,List<Found>out,Set<String>visited,int depth)throws IOException{if(depth>40||!visited.add(id))return;Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE,DocumentsContract.Document.COLUMN_LAST_MODIFIED};try(Cursor c=ctx.getContentResolver().query(children,cols,null,null,null)){if(c==null)throw new IOException("Storage provider returned no directory listing");while(c.moveToNext()){String child=c.getString(0),name=c.getString(1);if(name==null||name.startsWith("."))continue;if(DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)))walkTree(tree,child,name,parent,out,visited,depth+1);else if(NameParser.video(name))out.add(new Found(DocumentsContract.buildDocumentUriUsingTree(tree,child).toString(),name,parent,grand,c.getLong(3),c.getLong(4)));}}}
    void walkMedia(String volume,List<Found> out)throws IOException{
        if(android.os.Build.VERSION.SDK_INT>=29&&!android.provider.MediaStore.getExternalVolumeNames(ctx).contains(volume))throw new IOException("Media volume is not mounted");
        Uri base=android.provider.MediaStore.Video.Media.getContentUri(volume);
        String pathColumn=android.os.Build.VERSION.SDK_INT>=29?"relative_path":"_data";
        String[] columns={"_id","_display_name","_size","date_modified",pathColumn};
        try(Cursor c=ctx.getContentResolver().query(base,columns,null,null,null)){
            if(c==null)throw new IOException("Video index is unavailable");
            while(c.moveToNext()){String name=c.getString(1);if(name==null||!NameParser.video(name))continue;String path=c.getString(4);String parent="",grand="";
                if(path!=null&&!path.isEmpty()){File f=new File(path);File folder=android.os.Build.VERSION.SDK_INT>=29?f:f.getParentFile();if(folder!=null){parent=folder.getName();if(folder.getParentFile()!=null)grand=folder.getParentFile().getName();}}
                out.add(new Found(ContentUris.withAppendedId(base,c.getLong(0)).toString(),name,parent,grand,c.getLong(2),c.getLong(3)*1000L));
            }
        }
    }
    void scan(Source s,Status status)throws Exception{
        status.update("Checking "+s.label+"…");List<Found> found=new ArrayList<>();
        if(s.kind.equals("raw")){File root=new File(s.id);walkRaw(root,root.getName(),root.getParentFile()==null?"":root.getParentFile().getName(),found,new HashSet<>(),0);}else if(s.kind.equals("media")){walkMedia(s.id.substring("mediastore:".length()),found);}else{Uri tree=Uri.parse(s.id);walkTree(tree,DocumentsContract.getTreeDocumentId(tree),s.label,"",found,new HashSet<>(),0);}
        SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
            // Mark absent only after a complete successful enumeration. Existing rows, progress and matches survive.
            ContentValues off=new ContentValues();off.put("available",0);d.update("files",off,"source=?",new String[]{s.id});int added=0;
            for(Found f:found){boolean exists=false,unmatched=false;String oldKey="";try(Cursor c=d.rawQuery("SELECT f.match_key,COALESCE(m.tmdb,0),COALESCE(m.manual,0) FROM files f LEFT JOIN matches m ON f.match_key=m.key WHERE f.uri=?",new String[]{f.uri})){if(c.moveToFirst()){exists=true;oldKey=c.getString(0);unmatched=c.getInt(1)==0&&c.getInt(2)==0;}}
                ContentValues v=new ContentValues();v.put("available",1);v.put("bytes",f.size);v.put("modified",f.modified);v.put("source",s.id);v.put("name",f.name);
                if(exists){if(unmatched){NameParser.Parsed p=NameParser.parse(f.name,f.parent,f.grand);v.put("match_key",p.key());v.put("title",p.title);v.put("year",p.year);v.put("tv",p.tv?1:0);v.put("season",p.season);v.put("episode",p.episode);if(!oldKey.equals(p.key())){try(Cursor fav=d.rawQuery("SELECT key FROM favorites WHERE key=?",new String[]{oldKey})){if(fav.moveToFirst()){ContentValues fv=new ContentValues();fv.put("key",p.key());d.insertWithOnConflict("favorites",null,fv,SQLiteDatabase.CONFLICT_IGNORE);}}}}d.update("files",v,"uri=?",new String[]{f.uri});}else{ NameParser.Parsed p=NameParser.parse(f.name,f.parent,f.grand);v.put("uri",f.uri);v.put("match_key",p.key());v.put("title",p.title);v.put("year",p.year);v.put("tv",p.tv?1:0);v.put("season",p.season);v.put("episode",p.episode);v.put("added",System.currentTimeMillis());d.insertOrThrow("files",null,v);added++;}}
            d.setTransactionSuccessful();status.update(found.size()+" files found · "+added+" new");
        }finally{d.endTransaction();}
    }
    List<Item> pending(boolean retry){List<Item> all=titles("f.available=1",null,"f.added",0);List<Item> out=new ArrayList<>();for(Item i:all)if(i.status.isEmpty()||retry&&((!i.status.equals("matched")&&!i.status.equals("provisional"))||!validArt(i.poster)||!validArt(i.backdrop)))out.add(i);Collections.sort(out,(x,y)->Integer.compare(repairPriority(x),repairPriority(y)));return out;}
    int repairPriority(Item i){return !validArt(i.poster)&&!validArt(i.backdrop)?0:1;}
    boolean validArt(String p){return p!=null&&!p.isEmpty()&&new File(p).isFile()&&new File(p).length()>0;}
    String safeImage(String path,String size){try{return image(path,size);}catch(Exception e){lastArtIssue=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();return "";}}
    String alternativeArt(Item i,int id,String kind,String size){try{JSONObject data=api((i.tv?"tv/":"movie/")+id+"/images?include_image_language=en,null");JSONArray list=data.optJSONArray(kind);if(list!=null)for(int n=0;n<Math.min(3,list.length());n++){JSONObject img=list.optJSONObject(n);if(img==null)continue;String p=safeImage(img.optString("file_path"),size);if(!p.isEmpty())return p;}}catch(Exception ignored){}return "";}
    String metadataSummary(){List<Item> all=titles("f.available=1",null,"f.added",0);int matched=0,art=0,review=0;for(Item i:all){if(i.tmdb>0)matched++;if(i.status.equals("provisional"))review++;if(validArt(i.poster)||validArt(i.backdrop))art++;}return matched+"/"+all.size()+" matched · "+art+" with artwork"+(review>0?" · "+review+" suggested matches":"");}

    void saveMatch(Item i,JSONObject obj,boolean manual)throws Exception{ContentValues v=new ContentValues();v.put("key",i.key);v.put("tmdb",obj.optInt("id"));v.put("title",obj.optString(i.tv?"name":"title",i.title));String date=obj.optString(i.tv?"first_air_date":"release_date","");v.put("year",date.length()>=4?date.substring(0,4):i.year);v.put("overview",obj.optString("overview"));String poster=validArt(i.poster)&&i.tmdb==obj.optInt("id")?i.poster:safeImage(obj.optString("poster_path"),"w342");String backdrop=validArt(i.backdrop)&&i.tmdb==obj.optInt("id")?i.backdrop:safeImage(obj.optString("backdrop_path"),"w780");if(poster.isEmpty())poster=alternativeArt(i,obj.optInt("id"),"posters","w342");if(backdrop.isEmpty())backdrop=alternativeArt(i,obj.optInt("id"),"backdrops","w780");v.put("poster",poster);v.put("backdrop",backdrop);JSONArray g=obj.optJSONArray("genres");List<String> names=new ArrayList<>();if(g!=null)for(int x=0;x<g.length();x++)names.add(g.getJSONObject(x).optString("name"));v.put("genres",android.text.TextUtils.join(" • ",names));v.put("rating",obj.optDouble("vote_average",0)>0?String.format(Locale.US,"%.1f",obj.optDouble("vote_average")):"");v.put("status","matched");v.put("manual",manual?1:0);getWritableDatabase().insertWithOnConflict("matches",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
    void unmatched(Item i){ContentValues v=new ContentValues();v.put("key",i.key);v.put("status","unmatched");getWritableDatabase().insertWithOnConflict("matches",null,v,SQLiteDatabase.CONFLICT_IGNORE);}
    static String normalizeCredential(String value){
        String s=value==null?"":value.trim();
        if(s.regionMatches(true,0,"Bearer ",0,7))s=s.substring(7);
        if(s.regionMatches(true,0,"api_key=",0,8))s=s.substring(8);
        return s.replaceAll("[\\s\\p{Z}\\u200B\\uFEFF]+","");
    }
    static String credentialType(String s){
        if(s.matches("[0-9a-fA-F]{32}"))return "v3 API key";
        if(s.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"))return "read access token";
        return "unrecognized";
    }
    String token(){return normalizeCredential(ctx.getSharedPreferences("settings",0).getString("tmdb",""));}
    JSONObject api(String path)throws Exception{
        for(int attempt=0;;attempt++){try{return api(path,token());}catch(IOException ex){String msg=ex.getMessage();boolean retry=msg!=null&&(msg.startsWith("TMDB HTTP 429")||msg.startsWith("TMDB HTTP 5"))||ex instanceof java.net.SocketTimeoutException;if(!retry||attempt>=3)throw ex;Thread.sleep(1000L*(1L<<attempt));}}
    }
    JSONObject api(String path,String supplied)throws Exception{
        String token=normalizeCredential(supplied),type=credentialType(token);
        if(token.isEmpty())throw new IOException("TMDB credential missing");
        if(type.equals("unrecognized"))throw new IOException("Invalid credential format ("+token.length()+" characters). Expected a 32-character API key or a read access token.");
        String url="https://api.themoviedb.org/3/"+path;
        boolean bearer=type.equals("read access token");
        if(!bearer)url+=(url.contains("?")?"&":"?")+"api_key="+URLEncoder.encode(token,"UTF-8");
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
        if(bearer)c.setRequestProperty("Authorization","Bearer "+token);
        c.setRequestProperty("Accept","application/json");
        try{
            int code=c.getResponseCode();
            if(code!=200){
                int tmdbStatus=0;
                try(InputStream err=c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    if(err!=null){copy(err,out,16384);tmdbStatus=new JSONObject(out.toString("UTF-8")).optInt("status_code");}
                }catch(Exception ignored){}
                throw new IOException("TMDB HTTP "+code+" ("+type+", "+token.length()+" characters"+(tmdbStatus==0?"":", TMDB status "+tmdbStatus)+")"+(code==401?". Check the saved credential or try the read access token.":""));
            }
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){copy(in,out,8*1024*1024);return new JSONObject(out.toString("UTF-8"));}
        }finally{c.disconnect();}
    }
    JSONObject testCredential(String token)throws Exception{return api("movie/550?language=en-US",token);}
    JSONArray search(Item i,String q,boolean useYear)throws Exception{return api("search/"+(i.tv?"tv":"movie")+"?include_adult=false&language=en-US&query="+URLEncoder.encode(q,"UTF-8")+(useYear&&!i.year.isEmpty()?"&"+(i.tv?"first_air_date_year":"year")+"="+i.year:"")).optJSONArray("results");}
    static class Candidate {JSONObject data;int score;Candidate(JSONObject d,int s){data=d;score=s;}}
    double prominence(JSONObject x){return Math.log1p(Math.max(0,x.optInt("vote_count")))+0.5*Math.log1p(Math.max(0,x.optDouble("popularity",0)));}
    boolean clearlyDominant(JSONObject first,JSONObject second){
        int a=first.optInt("vote_count"),b=second.optInt("vote_count");
        return a>=100&&a>=Math.max(1,b)*3L&&prominence(first)-prominence(second)>=1.0;
    }
    JSONArray alternateTitles(Item i,int id)throws Exception{
        JSONObject data=api((i.tv?"tv/":"movie/")+id+"/alternative_titles");
        JSONArray a=data.optJSONArray(i.tv?"results":"titles");return a==null?new JSONArray():a;
    }
    final Map<String,JSONArray> collectionCache=new HashMap<>();
    JSONObject collectionMatch(Item i)throws Exception{
        if(i.tv)return null;
        TitleMatcher.Numbered number=TitleMatcher.numbered(i.title);
        if(number==null)return null;
        JSONArray results=api("search/collection?language=en-US&query="+URLEncoder.encode(number.root,"UTF-8")).optJSONArray("results");
        if(results==null)return null;
        JSONObject best=null;int score=0;boolean tie=false;
        for(int n=0;n<Math.min(20,results.length());n++){
            JSONObject r=results.optJSONObject(n);if(r==null)continue;
            int s=TitleMatcher.collectionScore(number.root,r.optString("name"));
            if(s>score){score=s;best=r;tie=false;}else if(s>0&&s==score)tie=true;
        }
        if(best==null||score<85||tie)return null;
        int id=best.optInt("id");if(id<=0)return null;
        String key=String.valueOf(id);
        JSONArray parts=collectionCache.get(key);
        if(parts==null){parts=api("collection/"+id+"?language=en-US").optJSONArray("parts");if(parts!=null)collectionCache.put(key,parts);}
        if(parts==null)return null;
        List<JSONObject> sorted=new ArrayList<>();
        for(int n=0;n<parts.length();n++){JSONObject x=parts.optJSONObject(n);if(x!=null&&x.optInt("id")>0&&x.optString("release_date").matches("\\d{4}-\\d{2}-\\d{2}"))sorted.add(x);}
        sorted.sort(Comparator.comparing(x->x.optString("release_date")));
        if(number.index>sorted.size())return null;
        JSONObject chosen=sorted.get(number.index-1);
        if(!i.year.isEmpty()&&!chosen.optString("release_date").startsWith(i.year))return null;
        // Chronological numbering can include spin-offs, so this is always reviewable.
        return chosen;
    }
    void identify(Item i)throws Exception{
        lastArtIssue="";lastMatchIssue="";
        if(i.tmdb>0){match(i,i.tmdb,false);return;}
        Map<Integer,Candidate> candidates=new HashMap<>();
        Map<Integer,JSONObject> alternatives=new LinkedHashMap<>();
        int queries=0;StringBuilder trace=new StringBuilder();
        for(String q:TitleMatcher.queries(i.title)){
            if(q.trim().isEmpty()||++queries>6)continue;
            boolean strong=false;
            for(int pass=0;pass<(i.year.isEmpty()?1:2);pass++){
                JSONArray results=search(i,q,pass==0);
                if(results==null)continue;
                if(trace.length()<220){trace.append(q).append(": ");for(int n=0;n<Math.min(2,results.length());n++){JSONObject x=results.optJSONObject(n);if(x!=null)trace.append(x.optString(i.tv?"name":"title")).append("; ");}}
                for(int n=0;n<Math.min(20,results.length());n++){
                    JSONObject x=results.getJSONObject(n);int id=x.optInt("id");if(id<=0)continue;
                    String title=x.optString(i.tv?"name":"title"),original=x.optString(i.tv?"original_name":"original_title"),date=x.optString(i.tv?"first_air_date":"release_date");
                    if(!i.year.isEmpty()&&!date.startsWith(i.year))continue;
                    int sim=Math.max(TitleMatcher.score(i.title,title),TitleMatcher.score(i.title,original));
                    if(sim==0&&i.tv&&i.title.matches("(?i).*\\s+(US|UK|AU|CA|NZ)$"))sim=Math.max(NameParser.similarity(q,title),NameParser.similarity(q,original))-5;
                    if(n<4&&x.optInt("vote_count")>=10)alternatives.putIfAbsent(id,x);
                    if(sim<80||sim<94&&x.optInt("vote_count")<25)continue;
                    int score=sim+(!i.year.isEmpty()?30:0);
                    Candidate prev=candidates.get(id);if(prev==null||prev.score<score)candidates.put(id,new Candidate(x,score));
                    if(sim>=94)strong=true;
                }
                if(strong)break;
            }
            if(strong)break;
        }
        // TMDB's alternative title endpoint supplies regional and franchise names
        // not present in the primary title returned by search.
        if(candidates.isEmpty()){
            List<JSONObject> likely=new ArrayList<>(alternatives.values());
            likely.sort((x,y)->Double.compare(prominence(y),prominence(x)));
            for(int n=0;n<Math.min(5,likely.size());n++){
                JSONObject x=likely.get(n);int id=x.optInt("id");
                try{JSONArray names=alternateTitles(i,id);int sim=0;
                    for(int j=0;j<names.length();j++){JSONObject alt=names.optJSONObject(j);if(alt!=null)sim=Math.max(sim,TitleMatcher.score(i.title,alt.optString("title")));}
                    if(sim>=94)candidates.put(id,new Candidate(x,sim-2+(!i.year.isEmpty()?30:0)));
                }catch(IOException ex){String msg=ex.getMessage();if(msg!=null&&(msg.startsWith("TMDB HTTP 401")||msg.startsWith("TMDB HTTP 403")||msg.startsWith("TMDB HTTP 429")))throw ex;}
            }
        }
        List<Candidate> ranked=new ArrayList<>(candidates.values());
        ranked.sort((x,y)->{int c=Integer.compare(y.score,x.score);return c!=0?c:Double.compare(prominence(y.data),prominence(x.data));});
        if(ranked.isEmpty()||ranked.get(0).score-(i.year.isEmpty()?0:30)<94){
            JSONObject sequel=collectionMatch(i);
            if(sequel!=null){matchInternal(i,sequel.optInt("id"),false,true);lastMatchIssue="Suggested franchise match: "+sequel.optString("title");return;}
        }
        if(ranked.isEmpty()){lastMatchIssue="No sufficiently close result. Search: "+trace;unmatched(i);return;}
        Candidate best=ranked.get(0);
        int baseScore=best.score-(i.year.isEmpty()?0:30);
        boolean uncertain=baseScore<94;
        if(ranked.size()>1){Candidate second=ranked.get(1);
            if(best.score==second.score&&!clearlyDominant(best.data,second.data))uncertain=true;
            if(baseScore<94&&second.score>=best.score-2&&!clearlyDominant(best.data,second.data)){lastMatchIssue="Competing partial matches";unmatched(i);return;}
        }
        matchInternal(i,best.data.optInt("id"),false,uncertain);
        if(uncertain)lastMatchIssue="Suggested match: "+best.data.optString(i.tv?"name":"title")+" ("+best.data.optString(i.tv?"first_air_date":"release_date")+")";
    }
    void match(Item i,int id,boolean manual)throws Exception{
        matchInternal(i,id,manual,!manual&&i.status.equals("provisional"));
    }
    void matchInternal(Item i,int id,boolean manual,boolean uncertain)throws Exception{
        JSONObject x=api((i.tv?"tv/":"movie/")+id+"?language=en-US");
        boolean priorManual=false;try(Cursor c=getReadableDatabase().rawQuery("SELECT manual FROM matches WHERE key=?",new String[]{i.key})){priorManual=c.moveToFirst()&&c.getInt(0)!=0;}
        saveMatch(i,x,manual||priorManual);
        if(uncertain&&!manual&&!priorManual){ContentValues v=new ContentValues();v.put("status","provisional");getWritableDatabase().update("matches",v,"key=?",new String[]{i.key});}
    }
    void confirmMatch(Item i){ContentValues v=new ContentValues();v.put("status","matched");v.put("manual",1);getWritableDatabase().update("matches",v,"key=?",new String[]{i.key});}
    String image(String path,String size)throws Exception{if(path==null||path.isEmpty()||path.equals("null")||!path.matches("/[A-Za-z0-9_.-]+"))return "";File dest=new File(artwork,size+"_"+path.substring(1));if(dest.isFile()&&dest.length()>0)return dest.getAbsolutePath();File tmp=new File(dest.getPath()+".tmp");HttpURLConnection c=(HttpURLConnection)new URL("https://image.tmdb.org/t/p/"+size+path).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);try{int code=c.getResponseCode();if(code==404)return "";if(code!=200)throw new IOException("Artwork HTTP "+code);try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){copy(in,out,16*1024*1024);}if(!tmp.renameTo(dest))throw new IOException("Cannot save artwork (check device free space)");return dest.getAbsolutePath();}finally{c.disconnect();tmp.delete();}}
    static void copy(InputStream in,OutputStream out,int max)throws IOException{byte[] b=new byte[8192];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("Response too large");out.write(b,0,n);}}
    void fetchSeasons(Status status)throws Exception{
        Map<String,Set<Integer>> wanted=new LinkedHashMap<>(); Map<String,Item> representative=new HashMap<>();
        for(Item i:query("f.tv=1 AND f.available=1 AND m.tmdb>0",null,"f.match_key,f.season",0)){if(i.season<0)continue;String key=i.tmdb+":"+i.season;wanted.computeIfAbsent(key,k->new HashSet<>()).add(i.episode);representative.put(key,i);}
        for(Map.Entry<String,Set<Integer>> entry:wanted.entrySet()){String key=entry.getKey();Item i=representative.get(key);JSONObject obj=seasonJson(key);boolean changed=obj==null;
            if(obj==null){status.update("Episodes · "+i.title+" S"+i.season);obj=api("tv/"+i.tmdb+"/season/"+i.season+"?language=en-US");}
            JSONArray es=obj.optJSONArray("episodes");if(es!=null)for(int n=0;n<es.length();n++){JSONObject ep=es.getJSONObject(n);if(entry.getValue().contains(ep.optInt("episode_number"))&&!validArt(ep.optString("local_still"))){String still=safeImage(ep.optString("still_path"),"w342");if(!still.isEmpty()){ep.put("local_still",still);changed=true;}}}
            if(changed){ContentValues v=new ContentValues();v.put("key",key);v.put("json",obj.toString());getWritableDatabase().insertWithOnConflict("seasons",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
        }
    }
    String repairReport(){return ctx.getSharedPreferences("settings",0).getString("repair_report","No repair report yet.");}
    void saveRepairReport(String s){ctx.getSharedPreferences("settings",0).edit().putString("repair_report",s).apply();}
    JSONObject seasonJson(String key){try(Cursor c=getReadableDatabase().rawQuery("SELECT json FROM seasons WHERE key=?",new String[]{key})){if(c.moveToFirst())return new JSONObject(c.getString(0));}catch(Exception ignored){}return null;}
    JSONObject episode(Item i){JSONObject j=seasonJson(i.tmdb+":"+i.season);if(j!=null){JSONArray es=j.optJSONArray("episodes");if(es!=null)for(int n=0;n<es.length();n++){JSONObject ep=es.optJSONObject(n);if(ep!=null&&ep.optInt("episode_number")==i.episode)return ep;}}return new JSONObject();}
}
