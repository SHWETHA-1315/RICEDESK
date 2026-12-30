import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.time.*;
import java.math.*;
import static java.nio.charset.StandardCharsets.UTF_8;

class Rice {
 static Path file=Path.of("stock.tsv");
 static String token=UUID.randomUUID().toString();
 static int num(String s){int n=Integer.parseInt(s);if(n<0||n>10000000)throw new IllegalArgumentException();return n;}
 static String clean(String s){
   s=s.strip().replaceAll("\\s+"," ");
   if(s.length()>90||s.matches("^[=+@-].*")||s.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException();
   return s;
 }
 static String save(String data,String body)throws Exception{
   Map<String,String> p=new HashMap<>();
   for(String pair:body.split("&")){
     String[] a=pair.split("=",2);p.put(a[0],clean(URLDecoder.decode(a[1],UTF_8)));
   }
   String op=p.get("op"),name=p.getOrDefault("name",""),id=p.getOrDefault("id","");
   int q=num(p.get("qty")),min=0,balance=0;
   String kg="",cost="";
   boolean add=op.equals("New"),found=false;
   if(add){
     if(name.isBlank())return "Enter a rice variety";
     kg=new BigDecimal(p.get("kg")).stripTrailingZeros().toPlainString();
     cost=new BigDecimal(p.get("cost")).setScale(2).toPlainString();
     if(!kg.matches("[0-9]{1,4}(\\.[0-9]{1,3})?")||Double.parseDouble(kg)<=0||!cost.matches("[0-9]{1,8}\\.[0-9]{2}"))return "Check weight and cost";
     min=num(p.get("min"));id=UUID.randomUUID().toString();
   }else if(q==0||!Set.of("In","Out").contains(op))return "Enter a positive bag count";
   for(String line:data.lines().toList()){
     String[] a=line.split("\t",-1);
     if(add&&name.equalsIgnoreCase(a[2])&&kg.equals(a[3]))return "Already listed. Use Stock in.";
     if(id.equals(a[1])){
       found=true;name=a[2];kg=a[3];cost=a[4];min=num(a[5]);balance=num(a[8]);
     }
   }
   if(!add&&!found)return "Select a bag type";
   balance+=op.equals("Out")?-q:q;
   if(balance<0)return "Only "+(balance+q)+" bags available";
   if(balance>10000000)return "Stock limit exceeded";
   String row=String.join("\t",Instant.now().toString(),id,name,kg,cost,""+min,op,""+q,""+balance,p.getOrDefault("note",""));
   Path tmp=Path.of("stock.tmp");
   Files.writeString(tmp,data+row+"\n");
   Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   return "";
 }
 static void handle(HttpExchange x)throws java.io.IOException{
   String r=x.getRequestURI().getPath(),out="Invalid request",type="text/plain";int code=400;
   try{
     if(r.equals("/")&&x.getRequestMethod().equals("GET")){
       out=Files.readString(Path.of("index.html")).replace("TOKEN",token);type="text/html";code=200;
     }else if(r.equals("/stock")&&token.equals(x.getRequestHeaders().getFirst("X-Key"))){
       String data=Files.exists(file)?Files.readString(file):"";
       if(x.getRequestMethod().equals("POST")){
         out=save(data,new String(x.getRequestBody().readNBytes(8192),UTF_8));code=out.isEmpty()?200:400;
       }else {out=data;code=200;}
     }
   }catch(java.io.IOException e){out="Storage error. Check folder permissions.";code=500;}
   catch(Exception e){out="Check the entered values";}
   byte[] b=out.getBytes(UTF_8);
   x.getResponseHeaders().set("Content-Type",type+"; charset=utf-8");
   x.getResponseHeaders().set("Cache-Control","no-store");
   x.sendResponseHeaders(code,b.length);try(var stream=x.getResponseBody()){stream.write(b);}
 }
 public static void main(String[] args)throws Exception{
   var server=HttpServer.create(new InetSocketAddress("127.0.0.1",8765),0);
   server.createContext("/",Rice::handle);server.start();
   String url="http://127.0.0.1:8765/";
   System.out.println("RiceDesk running at "+url+"  Keep this window open.");
   if(java.awt.Desktop.isDesktopSupported())java.awt.Desktop.getDesktop().browse(URI.create(url));
 }
}
