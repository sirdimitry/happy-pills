package local.doseclock.med;

import java.io.*;
import java.util.*;

final class CatalogCsv {
 private final PushbackReader reader;
 CatalogCsv(Reader reader){this.reader=new PushbackReader(new BufferedReader(reader,32768),1);}
 List<String> row() throws IOException{
  ArrayList<String> values=new ArrayList<>(28);StringBuilder field=new StringBuilder();boolean quoted=false,ended=false,entered=false;
  while(true){
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
   int x=reader.read();
   if(x<0){
    if(quoted)throw new IOException("Incomplete quoted field");
    if(!entered)return null;values.add(field.toString());return values;
   }
   entered=true;
   if(quoted){
    if(x=='"'){int y=reader.read();if(y=='"')field.append('"');else{if(y>=0)reader.unread(y);quoted=false;ended=true;}}
    else field.append((char)x);
   }else if(x==',' || x=='\r'||x=='\n'){
    values.add(field.toString());field.setLength(0);ended=false;
    if(x==','){if(values.size()>64)throw new IOException("Too many columns");}
    else{if(x=='\r'){int y=reader.read();if(y>=0&&y!='\n')reader.unread(y);}return values;}
   }else if(x=='"'&&field.length()==0&&!ended){quoted=true;}
   else if(ended)throw new IOException("Invalid CSV separator");
   else field.append((char)x);
   if(field.length()>32768)throw new IOException("Unexpected field length");
  }
 }
 static final String[] KEYS={"prod_sell_name","prod_name","prod_d_name","prod_form_name","glf_name","reg_id","prod_desc","prod_pack_1_2","prod_pack_1_size","prod_pack_1_name"};
 static String clean(String s){s=s.replaceAll("[\\p{Z}\\s]+"," ").trim();return s.substring(0,Math.min(440,s.length()));}
 static boolean gtin(String s){
  if(!s.matches("[0-9]{14}")||"00000000000000".equals(s))return false;
  int sum=0;for(int i=0;i<14;i++)sum+=(s.charAt(i)-'0')*(i%2==0?3:1);return sum%10==0;
 }
 static Map<String,String[]> build(Reader input)throws IOException{
  CatalogCsv parser=new CatalogCsv(input);List<String> header=parser.row();
  if(header==null||header.isEmpty())throw new IOException("No header");
  header.set(0,header.get(0).replace("\uFEFF",""));
  int id=header.indexOf("gtin"), status=header.indexOf("reg_status");
  if(id<0||status<0)throw new IOException("Missing reference fields");
  int[] indices=new int[KEYS.length];
  for(int i=0;i<KEYS.length;i++){indices[i]=header.indexOf(KEYS[i]);if(indices[i]<0)throw new IOException("Unrecognized schema");}
  Map<String,String[]> index=new TreeMap<>();Set<String> blocked=new HashSet<>();int n=0;
  for(List<String> row;(row=parser.row())!=null;){
   if(row.size()!=header.size()||++n>150000)throw new IOException("Unexpected row");
   String key=row.get(id);
   if(!"Действующий".equals(row.get(status))||!gtin(key)||blocked.contains(key))continue;
   String[] record=new String[indices.length];for(int i=0;i<record.length;i++)record[i]=clean(row.get(indices[i]));
   if(record[5].isEmpty()||(record[0].isEmpty()&&record[6].isEmpty()))continue;
   String[] prev=index.get(key);
   if(prev!=null&&(!prev[0].equals(record[0])||!prev[1].equals(record[1])||!prev[2].equals(record[2])||!prev[3].equals(record[3])||!prev[5].equals(record[5])||!prev[7].equals(record[7])||!prev[8].equals(record[8])||!prev[9].equals(record[9]))){
    index.remove(key);blocked.add(key);continue;
   }
   if(prev==null||rating(record)>rating(prev))index.put(key,record);
  }
  if(index.size()<50000)throw new IOException("Incomplete reference snapshot");return index;
 }
 private static int rating(String[] r){int n=0;for(String s:r)if(!s.isEmpty())n++;return n;}
}
