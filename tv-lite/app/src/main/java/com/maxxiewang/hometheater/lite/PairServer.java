package com.maxxiewang.hometheater.lite;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
/** Temporary, one-use, explicitly opened LAN pairing. No proxy, files, or remote-code execution. */
final class PairServer implements AutoCloseable {
    interface Receiver {void received(String type,String payload);}
    private static final int MAX_BODY=2*1024*1024,MAX_LINE=8192;
    private final ServerSocket server;private final String path,host,origin;private final Receiver receiver;
    private final long deadline;private final boolean searchOnly;private volatile boolean closed=false,used=false;
    PairServer(InetAddress address,Receiver receiver,long ttlMs)throws IOException{
        this(address,receiver,ttlMs,false);
    }
    PairServer(InetAddress address,Receiver receiver,long ttlMs,boolean searchOnly)throws IOException{
        this.searchOnly=searchOnly;this.receiver=receiver;server=new ServerSocket();server.bind(new InetSocketAddress(address,0));server.setSoTimeout(1000);
        path="/"+UUID.randomUUID().toString().replace("-","");host=address.getHostAddress()+":"+server.getLocalPort();origin="http://"+host;
        deadline=System.nanoTime()+java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(ttlMs);
        Thread t=new Thread(this::run,"tv-pairing");t.setDaemon(true);t.start();
    }
    static InetAddress privateAddress()throws SocketException{
        for(Enumeration<NetworkInterface> i=NetworkInterface.getNetworkInterfaces();i!=null&&i.hasMoreElements();){
            NetworkInterface n=i.nextElement();if(!n.isUp()||n.isLoopback())continue;
            for(Enumeration<InetAddress> a=n.getInetAddresses();a.hasMoreElements();){
                InetAddress address=a.nextElement();if(address instanceof Inet4Address&&address.isSiteLocalAddress()&&!address.isLoopbackAddress())return address;
            }
        }return null;
    }
    String address(){return origin+path;}
    private void run(){
        try{while(!closed&&!used&&System.nanoTime()<deadline){
            try(Socket s=server.accept()){s.setSoTimeout(5000);handle(s);}
            catch(SocketTimeoutException ignored){}catch(IOException ignored){}
        }}finally{close();}
    }
    private static String line(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();int c;
        while((c=in.read())!=-1){if(c=='\n')break;if(c!='\r')out.write(c);if(out.size()>MAX_LINE)throw new IOException("header too long");}
        if(c==-1&&out.size()==0)return null;return out.toString("ISO-8859-1");
    }
    private static String responsePage(String heading,String body){
        return "<!doctype html><html lang='zh-CN'><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1'><title>小迪影视</title><style>body{background:#101821;color:#edf4fa;font:16px system-ui;margin:24px}main{max-width:620px;margin:auto}textarea,select,button{box-sizing:border-box;width:100%;padding:12px;margin:8px 0;border:1px solid #526474;border-radius:8px}textarea{min-height:160px}button{background:#76d8a6;color:#11251f;font-weight:bold}</style><main><h1>"+heading+"</h1>"+body+"</main></html>";
    }
    private void handle(Socket s)throws IOException{
        InputStream in=new BufferedInputStream(s.getInputStream());String request=line(in);
        if(request==null)return;String[] fields=request.split(" ");Map<String,String> h=new HashMap<>();
        int n=0,bytes=0;for(String l;(l=line(in))!=null&&!l.isEmpty();){bytes+=l.length();if(++n>32||bytes>16000)throw new IOException("headers too large");int p=l.indexOf(':');if(p>0)h.put(l.substring(0,p).trim().toLowerCase(Locale.ROOT),l.substring(p+1).trim());}
        OutputStream out=s.getOutputStream();
        if(fields.length!=3||!same(path,fields[1])||!host.equals(h.get("host"))){reply(out,404,"Not Found","配置入口无效");return;}
        if(used||closed){reply(out,410,"Gone","配对已失效");return;}
        if(fields[0].equals("GET")){
            if(searchOnly){reply(out,200,"OK",responsePage("小迪影视 · 手机搜索","<p>输入影片名，或使用手机键盘的语音输入。提交后电视立即搜索。</p><form method=\'post\'><input type=\'hidden\' name=\'type\' value=\'search\'><input type=\'search\' name=\'payload\' maxlength=\'120\' required placeholder=\'影片名\' style=\'box-sizing:border-box;width:100%;padding:14px;font-size:18px\'><button type=\'submit\'>在电视上搜索</button></form>"));return;}
            reply(out,200,"OK",responsePage("小迪影视 · 配置片源","<p>请只导入你有权使用的点播配置。提交后需在电视上确认；同一局域网内临时有效，请勿发送账号密码。</p><form method='post'><label>配置形式</label><select name='type'><option value='url'>配置地址</option><option value='json'>JSON 内容</option></select><textarea name='payload' required placeholder='粘贴配置地址或 JSON'></textarea><button type='submit'>推送到电视</button></form>"));return;
        }
        if(!fields[0].equals("POST")){reply(out,405,"Method Not Allowed","不支持该操作");return;}
        if(h.containsKey("origin")&&!origin.equals(h.get("origin"))){reply(out,403,"Forbidden","来源校验失败");return;}
        if(h.containsKey("transfer-encoding")||!String.valueOf(h.get("content-type")).startsWith("application/x-www-form-urlencoded")){reply(out,415,"Unsupported Media Type","仅支持表单配置");return;}
        int length;try{length=Integer.parseInt(h.get("content-length"));}catch(Exception e){length=-1;}
        if(length<1||length>(searchOnly?8192:MAX_BODY)){reply(out,413,"Payload Too Large","配置过大或为空");return;}
        byte[] body=new byte[length];int read=0;while(read<length){int amount=in.read(body,read,length-read);if(amount<0)throw new EOFException();read+=amount;}String type="",payload="";
        for(String pair:new String(body,StandardCharsets.UTF_8).split("&")){int p=pair.indexOf('=');if(p<0)continue;String k=URLDecoder.decode(pair.substring(0,p),"UTF-8"),v=URLDecoder.decode(pair.substring(p+1),"UTF-8");if(k.equals("type"))type=v;else if(k.equals("payload"))payload=v.trim();}
        if(searchOnly?(!type.equals("search")||payload.isEmpty()||payload.length()>120):((!type.equals("url")&&!type.equals("json"))||payload.isEmpty())){reply(out,400,"Bad Request",searchOnly?"请输入120字以内的影片名":"请填写配置");return;}
        used=true;reply(out,200,"OK",responsePage("已发送",searchOnly?"<p>电视正在搜索。配对入口将自动关闭。</p>":"<p>请回到电视，确认是否应用本次配置。配对入口将自动关闭。</p>"));receiver.received(type,payload);
    }
    private static boolean same(String a,String b){return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),b.getBytes(StandardCharsets.UTF_8));}
    private static void reply(OutputStream out,int code,String reason,String content)throws IOException{
        byte[] data=content.getBytes(StandardCharsets.UTF_8);String head="HTTP/1.1 "+code+" "+reason+"\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "+data.length+"\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));out.write(data);out.flush();
    }
    @Override public void close(){closed=true;try{server.close();}catch(IOException ignored){}}
}
