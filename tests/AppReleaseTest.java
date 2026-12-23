package local.doseclock.med;
import org.json.*;
public final class AppReleaseTest {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);System.out.println("PASS "+m);}
 static JSONObject release(String v)throws Exception{
  String tag="v"+v,name="HappyPills-"+v+".apk";
  return new JSONObject().put("tag_name",tag).put("draft",false).put("prerelease",false).put("html_url",AppRelease.RELEASES+"/tag/"+tag)
   .put("assets",new JSONArray().put(new JSONObject().put("name",name).put("state","uploaded").put("size",123).put("browser_download_url",AppRelease.RELEASES+"/download/"+tag+"/"+name)));
 }
 public static void main(String[] args)throws Exception{
  check(AppRelease.compare("1.9","1.10")<0,"numeric version comparison");
  check(AppRelease.compare("1.72","v1.72.0")==0,"normalizes optional patch");
  check(AppRelease.version("v1.72-beta")==null,"reject prerelease tag");
  check("1.73".equals(AppRelease.parse(release("1.73"),"1.72")),"new stable uploaded APK");
  check("".equals(AppRelease.parse(release("1.72"),"1.72")),"same version");
  check("".equals(AppRelease.parse(release("1.52"),"1.72")),"no downgrade");
  check(AppRelease.parse(release("1.73").put("draft",true),"1.72")==null,"reject draft");
  check(AppRelease.parse(release("1.73").put("prerelease",true),"1.72")==null,"reject prerelease");
  check(AppRelease.parse(release("1.73").put("assets",new JSONArray()),"1.72")==null,"missing APK not current");
  check(AppRelease.parse(release("1.73").put("html_url","https://example.com/"),"1.72")==null,"untrusted link");
  JSONObject asset=release("1.73");asset.getJSONArray("assets").getJSONObject(0).put("browser_download_url","https://example.com/HappyPills-1.73.apk");
  check(AppRelease.parse(asset,"1.72")==null,"untrusted asset");
  check(AppRelease.due(0,100,false),"first launch");
  check(!AppRelease.due(100,100+AppRelease.HOUR-1,false),"one hour throttle");
  check(AppRelease.due(100,100+AppRelease.HOUR,false),"check on resume after hour");
  check(!AppRelease.due(100,100+AppRelease.RETRY-1,true),"failure throttled");
  check(AppRelease.due(100,100+AppRelease.RETRY,true),"failure retry on next resume");
  check(AppRelease.due(100,50,false),"clock rollback");
 }
}
