package local.doseclock.med;

import java.time.*;
import java.util.*;
import org.json.*;

public final class PackOrderTest {
 static final LocalDateTime MOVED=LocalDateTime.parse("2026-12-20T14:00:00");
 static Main.Batch pack(int quantity,String expiry,int order)throws Exception {
  JSONObject p=new JSONObject().put("q",quantity).put("pack_expiry",expiry).put("from","2026-12-01T11:00:00");
  p.put("use_priority",new JSONObject().put(MOVED.toString(),order));
  return new Main.Batch(p);
 }
 static void requires(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("PASS "+name);}
 public static void main(String[] args)throws Exception{
  Main.Batch expired=pack(99,"2026-12-10",0),old=pack(6,"2027-01-01",2),fresh=pack(3,"2027-08-01",1);
  List<Main.Batch> data=Arrays.asList(expired,old,fresh);
  Main.consume(data,new Main.Slot(1,2,MOVED.minusMinutes(1)));
  requires(old.q==4&&fresh.q==3&&expired.q==99,"past debits keep their original pack");
  Main.consume(data,new Main.Slot(2,2,MOVED.plusMinutes(1)));
  requires(old.q==4&&fresh.q==1&&expired.q==99,"future debits follow saved order, skip expired");
  requires(Main.spend(data,new Main.Slot(3,3,MOVED.plusMinutes(2))),"dose can span two packs");
  requires(old.q==2&&fresh.q==0,"top usable pack drained before reserve");
  requires(!Main.spend(data,new Main.Slot(4,3,MOVED.plusMinutes(3)))&&old.q==2,"failed forecast is nonmutating");
  Main.Batch reloadedOld=pack(6,"2027-01-01",2),reloadedFresh=pack(3,"2027-08-01",1);
  Main.consume(Arrays.asList(expired,reloadedOld,reloadedFresh),new Main.Slot(1,2,MOVED.minusMinutes(1)));
  requires(reloadedOld.q==4&&reloadedFresh.q==3,"undo replay restores stock to the debited pack");
 }
}
