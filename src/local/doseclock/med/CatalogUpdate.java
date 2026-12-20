package local.doseclock.med;

import android.app.job.*;
import android.content.*;
import android.util.AtomicFile;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

public final class CatalogUpdate extends JobService {
 static final int PERIODIC=51131, IMMEDIATE=51132;
 static final long DAY=86400000L, MAX=85L*1024*1024;
 static final String BASE_DATE="2026-12-17";
 static final String LATEST="https://xn--80aaani3am7aog.xn--80ajghhoc2aj1c8b.xn--p1ai/bi/api/opendata/7731376812-MDLPGtins/data/latest";
 private static final Pattern FILE=Pattern.compile("filename=\"?data-(\\d{8})-structure-\\d{8}\\.csv",Pattern.CASE_INSENSITIVE);
 private static final Object LOCK=new Object();
 private final Map<Integer,Thread> running=new HashMap<>();
 static SharedPreferences settings(Context c){return c.getSharedPreferences("public_catalog",Context.MODE_PRIVATE);}
 static AtomicFile cache(Context c){return new AtomicFile(new File(c.getFilesDir(),"public-mdlp.tsv.gz"));}
 static String date(Context c){
  if(!cache(c).getBaseFile().isFile())return BASE_DATE;
  String d=settings(c).getString("dataset",BASE_DATE);return d.compareTo(BASE_DATE)<0?BASE_DATE:d;
 }
 static int days(Context c){return settings(c).getInt("interval",30);}
 static void schedule(Context c,boolean manual){
  JobScheduler js=c.getSystemService(JobScheduler.class);if(js==null)return;
  int days=days(c);ComponentName service=new ComponentName(c,CatalogUpdate.class);
  if(days==0){js.cancel(PERIODIC);if(!manual){js.cancel(IMMEDIATE);return;}}
  if(days>0){JobInfo old=js.getPendingJob(PERIODIC);
   if(old==null||old.getIntervalMillis()!=days*DAY)js.schedule(new JobInfo.Builder(PERIODIC,service)
     .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setPersisted(true).setPeriodic(days*DAY).build());
  }
  long checked=settings(c).getLong("checked",0);
  long attempt=settings(c).getLong("attempt",0);
  long now=System.currentTimeMillis();
  if((manual||(days>0&&now-checked>=days*DAY&&now-attempt>=DAY))&&js.getPendingJob(IMMEDIATE)==null)
   js.schedule(new JobInfo.Builder(IMMEDIATE,service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
      .setBackoffCriteria(3*60*60*1000L,JobInfo.BACKOFF_POLICY_LINEAR).build());
 }
 @Override public boolean onStartJob(JobParameters p){
  int id=p.getJobId();Thread worker=new Thread(()->{
   Thread workerIdentity=Thread.currentThread();boolean ok=false;
   try{synchronized(LOCK){refresh(this);ok=true;}}catch(Exception invalid){}
   final boolean success=ok;
   new android.os.Handler(getMainLooper()).post(()->{
    if(running.get(id)!=workerIdentity)return;
    running.remove(id);jobFinished(p,!success);
   });
  },"public-catalog-download");
  running.put(id,worker);worker.start();return true;
 }
 @Override public boolean onStopJob(JobParameters p){Thread t=running.remove(p.getJobId());if(t!=null)t.interrupt();return true;}
 private static void interrupted()throws IOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();}
 static void refresh(Context c)throws IOException{
  interrupted();long now=System.currentTimeMillis();
  settings(c).edit().putLong("attempt",now).apply();
  try{
   HttpsURLConnection head=connect("HEAD");String newest;
   try{newest=version(head);}finally{head.disconnect();}
   if(newest.compareTo(date(c))<0)throw new IOException("Older reference snapshot");
   if(newest.compareTo(date(c))>0){
    HttpsURLConnection get=connect("GET");
    try{
     if(!newest.equals(version(get)))throw new IOException("Reference changed while fetching");
     long n=get.getContentLengthLong();if(n<1_000_000||n>MAX)throw new IOException("Unexpected reference size");
     Map<String,String[]> values;
     try(ExactStream bytes=new ExactStream(get.getInputStream(),n);Reader csv=new InputStreamReader(bytes,StandardCharsets.UTF_8.newDecoder())){
      values=CatalogCsv.build(csv);if(bytes.read!=n)throw new IOException("Incomplete reference transfer");
     }
     interrupted();save(c,values);
    }finally{get.disconnect();}
   }
   settings(c).edit().putString("dataset",newest).putLong("checked",now).putBoolean("failed",false).commit();
  }catch(IOException|RuntimeException failure){
   if(!Thread.currentThread().isInterrupted())settings(c).edit().putBoolean("failed",true).apply();
   throw failure;
  }
 }
 private static HttpsURLConnection connect(String method)throws IOException{
  HttpsURLConnection h=(HttpsURLConnection)new URL(LATEST).openConnection();
  h.setInstanceFollowRedirects(false);h.setRequestMethod(method);h.setDoOutput(false);h.setUseCaches(false);
  h.setConnectTimeout(15000);h.setReadTimeout(25000);
  h.setRequestProperty("Accept","text/csv");h.setRequestProperty("Accept-Encoding","identity");h.setRequestProperty("User-Agent","HappyPills-PublicCatalog");
  return h;
 }
 private static String version(HttpsURLConnection h)throws IOException{
  if(h.getResponseCode()!=200||h.getContentType()==null||!h.getContentType().toLowerCase(Locale.ROOT).startsWith("text/csv"))
   throw new IOException("Invalid reference response");
  String header=h.getHeaderField("Content-Disposition");Matcher m=FILE.matcher(header==null?"":header);
  if(!m.find())throw new IOException("Unknown reference date");
  LocalDate day=LocalDate.parse(m.group(1),DateTimeFormatter.BASIC_ISO_DATE);
  if(day.isAfter(LocalDate.now(ZoneOffset.UTC).plusDays(2)))throw new IOException("Unexpected reference date");
  return day.toString();
 }
 private static void save(Context c,Map<String,String[]> rows)throws IOException{
  AtomicFile af=cache(c);FileOutputStream stream=af.startWrite();
  try{
   OutputStream shield=new FilterOutputStream(stream){@Override public void close()throws IOException{flush();}@Override public void write(byte[] b,int off,int len)throws IOException{out.write(b,off,len);}};
   try(BufferedWriter writer=new BufferedWriter(new OutputStreamWriter(new GZIPOutputStream(shield),StandardCharsets.UTF_8),32768)){
    for(Map.Entry<String,String[]> r:rows.entrySet()){interrupted();writer.write(r.getKey());for(String s:r.getValue()){writer.write('\t');writer.write(s);}writer.write('\n');}
   }
   interrupted();af.finishWrite(stream);
  }catch(Exception invalid){af.failWrite(stream);throw invalid;}
 }
 private static final class ExactStream extends FilterInputStream{
  final long expected; long read=0;
  ExactStream(InputStream in,long expected){super(in);this.expected=expected;}
  private void count(int n)throws IOException{if(n>0){read+=n;if(read>expected)throw new IOException("Overlong reference transfer");}}
  @Override public int read()throws IOException{interrupted();int n=super.read();if(n>=0)count(1);return n;}
  @Override public int read(byte[] b,int pos,int len)throws IOException{interrupted();int n=super.read(b,pos,len);count(n);return n;}
 }
}
