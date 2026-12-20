package local.doseclock.med;

import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;
import java.util.Locale;

final class Copy {
 static final String SYSTEM="system", LANGUAGE="ui_language", THEME="ui_theme";
 private static String pref(Context c,String key){return c.getSharedPreferences("private_plan",Context.MODE_PRIVATE).getString(key,SYSTEM);}
 static Locale language(Context c){
  String chosen=pref(c,LANGUAGE);
  if("ru".equals(chosen))return Locale.forLanguageTag("ru-RU");
  if("en".equals(chosen))return Locale.ENGLISH;
  LocaleList system=Resources.getSystem().getConfiguration().getLocales();
  if(Build.VERSION.SDK_INT>=33){
   LocaleManager m=c.getSystemService(LocaleManager.class);if(m!=null)system=m.getSystemLocales();
  }
  if(!system.isEmpty()){
   Locale first=system.get(0);
   if("ru".equals(first.getLanguage())||"en".equals(first.getLanguage()))return first;
  }
  return Locale.ENGLISH;
 }
 static Context appearance(Context c){
  Configuration config=new Configuration(c.getResources().getConfiguration());
  config.setLocale(language(c));
  String t=pref(c,THEME);
  if(!SYSTEM.equals(t))config.uiMode=(config.uiMode&~Configuration.UI_MODE_NIGHT_MASK)
    |("dark".equals(t)?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
  return c.createConfigurationContext(config);
 }
 static String text(Context c,int id){
  Locale locale=language(c);
  Configuration current=c.getResources().getConfiguration();
  if(!current.getLocales().isEmpty()&&locale.getLanguage().equals(current.getLocales().get(0).getLanguage()))return c.getString(id);
  Configuration local=new Configuration(current);local.setLocale(locale);
  return c.createConfigurationContext(local).getString(id);
 }
}
