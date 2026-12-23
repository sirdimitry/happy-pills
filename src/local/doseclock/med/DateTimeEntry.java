package local.doseclock.med;

import java.time.*;
import java.time.format.*;
import java.util.Locale;

final class DateTimeEntry {
 private static final DateTimeFormatter RUSSIAN=DateTimeFormatter.ofPattern("dd.MM.uuuu",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
 private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
 static String digits(String text){
  StringBuilder out=new StringBuilder();for(int i=0;i<text.length();i++){char c=text.charAt(i);int n=Character.digit(c,10);if(n>=0)out.append((char)('0'+n));}return out.toString();
 }
 static String timeMask(String raw){
  String value=raw.trim();
  if(value.matches("[0-9]:[0-9]{2}"))return "0"+value;
  String d=digits(raw);if(d.length()>4)d=d.substring(0,4);
  return d.length()<=2?d:d.substring(0,2)+":"+d.substring(2);
 }
 static LocalTime parseTime(String value){
  if(!value.trim().matches("(?:[0-9]{4}|[0-9]{1,2}:[0-9]{2})"))throw new DateTimeException("time");
  String masked=timeMask(value);return LocalTime.parse(masked,CLOCK);
 }
 static String dateDisplay(LocalDate date,boolean dayFirst){return dayFirst?date.format(RUSSIAN):date.toString();}
 static String dateMask(String raw,boolean dayFirst){
  String text=raw.trim().replace('/','.');
  if(text.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return dayFirst?text.substring(8,10)+"."+text.substring(5,7)+"."+text.substring(0,4):text;
  if(text.matches("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}"))return dayFirst?text:text.substring(6,10)+"-"+text.substring(3,5)+"-"+text.substring(0,2);
  String d=digits(raw);if(d.length()>8)d=d.substring(0,8);
  int a=dayFirst?2:4,b=dayFirst?4:6;String sep=dayFirst?".":"-";
  return d.length()<=a?d:d.length()<=b?d.substring(0,a)+sep+d.substring(a):d.substring(0,a)+sep+d.substring(a,b)+sep+d.substring(b);
 }
 static LocalDate parseDate(String raw,boolean dayFirst){
  String value=raw.trim().replace('/','.');
  if(value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return LocalDate.parse(value,DateTimeFormatter.ISO_LOCAL_DATE);
  if(value.matches("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}"))return LocalDate.parse(value,RUSSIAN);
  if(value.matches("[0-9]{8}"))return parseDate(dateMask(value,dayFirst),dayFirst);
  throw new DateTimeException("date");
 }
}
