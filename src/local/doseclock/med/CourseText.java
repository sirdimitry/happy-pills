package local.doseclock.med;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CourseText {
    private static final Pattern LAST=Pattern.compile("(?:(?:последний\\s+(?:при[её]м|день)|окончание\\s+курса)\\s*[:—-]?\\s*|до\\s+)(\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[./]\\d{1,2}[./]\\d{4})(?!\\d|[./-]\\d)");
    private static final Pattern DURATION=Pattern.compile("(?:курс\\s*[:—-]?|в\\s+течение)\\s*([1-9]\\d{0,2})\\s*(дней|день|дня|недель|неделя|недели)(?![\\p{L}])");

    static LocalDate extract(String input, LocalDate start) {
        if(input==null||input.length()>12000) return null;
        String s=input.toLowerCase(Locale.ROOT).replace('\u00a0',' ');
        Set<LocalDate> result=new HashSet<>();
        try {
            Matcher dates=LAST.matcher(s);
            while(dates.find()){
                String raw=dates.group(1);LocalDate date;
                if(raw.indexOf('-')>=0) date=LocalDate.parse(raw);
                else {String[] p=raw.split("[./]");date=LocalDate.of(Integer.parseInt(p[2]),Integer.parseInt(p[1]),Integer.parseInt(p[0]));}
                if(date.getYear()<2000||date.getYear()>2100||(start!=null&&date.isBefore(start)))return null;
                result.add(date);
            }
            Matcher days=DURATION.matcher(s);
            while(days.find()){
                if(start==null)return null;
                int length=Integer.parseInt(days.group(1))*(days.group(2).startsWith("нед")?7:1);
                if(length>730)return null;
                result.add(start.plusDays(length-1));
            }
        } catch(RuntimeException invalid) {return null;}
        return result.size()==1?result.iterator().next():null;
    }
}
