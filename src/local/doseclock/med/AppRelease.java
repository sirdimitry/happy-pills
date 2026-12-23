package local.doseclock.med;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Public release metadata only; never sends cabinet data or downloads an APK. */
final class AppRelease {
 static final String RELEASES="https://github.com/sirdimitry/happy-pills/releases";
 static final String API="https://api.github.com/repos/sirdimitry/happy-pills/releases/latest";
 static final long HOUR=3600000L, RETRY=300000L;
 static int[] version(String s){
  if(s==null||!s.matches("v?[0-9]{1,6}\\.[0-9]{1,6}(\\.[0-9]{1,6})?"))return null;
  String[] p=s.replaceFirst("^v","").split("\\.");
  return new int[]{Integer.parseInt(p[0]),Integer.parseInt(p[1]),p.length==3?Integer.parseInt(p[2]):0};
 }
 static int compare(String a,String b){
  int[] x=version(a),y=version(b);
  if(x==null||y==null)throw new IllegalArgumentException("Invalid version");
  for(int i=0;i<3;i++)if(x[i]!=y[i])return Integer.compare(x[i],y[i]);
  return 0;
 }
 static boolean due(long last,long now,boolean failed){return last<=0||now<last||now-last>=(failed?RETRY:HOUR);}
 // null means failed/unverifiable; empty means stable release no newer than installed.
 static String parse(JSONObject release,String installed){
  String tag=release.optString("tag_name");
  if(version(installed)==null||version(tag)==null||!tag.startsWith("v")||
    release.optBoolean("draft",true)||release.optBoolean("prerelease",true)||
    !(RELEASES+"/tag/"+tag).equals(release.optString("html_url")))return null;
  if(compare(tag,installed)<=0)return "";
  String v=tag.substring(1),file="HappyPills-"+v+".apk";
  JSONArray assets=release.optJSONArray("assets");
  if(assets!=null)for(int i=0;i<assets.length();i++){
   JSONObject a=assets.optJSONObject(i);
   if(a!=null&&file.equals(a.optString("name"))&&"uploaded".equals(a.optString("state"))&&a.optLong("size",0)>0&&
     (RELEASES+"/download/"+tag+"/"+file).equals(a.optString("browser_download_url")))return v;
  }
  return null;
 }
 static String fetch(String installed)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();
  c.setInstanceFollowRedirects(false);c.setConnectTimeout(7000);c.setReadTimeout(7000);
  c.setRequestProperty("Accept","application/vnd.github+json");c.setRequestProperty("User-Agent","HappyPills-Android-UpdateCheck");
  try{
   if(c.getResponseCode()!=200)return null;
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] b=new byte[8192];int n,total=0;
    while((n=in.read(b))!=-1){total+=n;if(total>1024*1024)return null;out.write(b,0,n);}
    return parse(new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8)),installed);
   }
  }finally{c.disconnect();}
 }
}
