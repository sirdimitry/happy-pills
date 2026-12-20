package local.doseclock.med;
import java.time.LocalDate;
final class CourseTest {
    static void t(String raw,String s,String e) {
        LocalDate got=CourseText.extract(raw,s==null?null:LocalDate.parse(s));
        if(!java.util.Objects.equals(got,e==null?null:LocalDate.parse(e))) throw new AssertionError(raw+":"+got);
    }
    public static void main(String[] args) {
        t("До 15.01.2030 включительно",null,"2030-01-15");
        t("Последний приём: 2030-01-15",null,"2030-01-15");
        t("Курс: 2 недели","2030-01-02","2030-01-15");
        t("В течение 1 дня","2030-01-02","2030-01-02");
        t("В течение 14 дней",null,null);
        t("До 15.01.2030. До 16.01.2030",null,null);
        t("До 29.02.2030",null,null);
        t("Документ от 01.01.2030, 500 мг, 7:00",null,null);
        t("До 01.01.2030","2030-01-02",null);
        System.out.println("9 course parser checks passed");
    }
}
