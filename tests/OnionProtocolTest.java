package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;

public final class OnionProtocolTest {
    interface Checked{void run()throws Exception;}
    static int checks;
    static void pass(boolean b,String t){if(!b)throw new AssertionError(t);checks++;System.out.println("PASS "+t);}
    static void reject(Checked r,String t)throws Exception{try{r.run();}catch(Exception e){pass(true,t);return;}throw new AssertionError(t);}
    static String randomOnion(){return OnionId.fromPublic(SignalCrypto.random(32));}
    static void handshake(SignalCrypto a,SignalCrypto b,String oa,String ob,String cap,boolean accept,boolean wrongTarget)throws Exception{
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            Future<String> receiver=worker.submit(()->{try(Socket s=server.accept()){s.setSoTimeout(4000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                TorHandshake.Result r=TorHandshake.server(in,out,b,ob,"B",peer->accept&&peer.pub.equals(a.hex)&&peer.onion.equals(oa)&&TorInvite.sameCapability(cap,peer.cap));
                if(!r.peer.statusV11)throw new AssertionError("Negotiation server");String value=TorHandshake.encrypted(in,r.cipher);TorHandshake.encrypted(out,r.cipher,"G");r.cipher.close();return value;
            }});
            try(Socket socket=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){
                socket.setSoTimeout(4000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                TorInvite target=new TorInvite(ob,wrongTarget?new SignalCrypto(SignalCrypto.generate()).hex:b.hex,cap);
                TorHandshake.Result r=TorHandshake.client(in,out,a,oa,"A",target);
                pass(r.peer.statusV11,"signed capability negotiated in both handshake directions");String frame="M "+UUID.randomUUID()+" private test";TorHandshake.encrypted(out,r.cipher,frame);
                pass(TorHandshake.encrypted(in,r.cipher).equals("G"),"mutual authenticated encrypted stream and reverse response");
                pass(receiver.get(5,TimeUnit.SECONDS).equals(frame),"recipient decrypts only authenticated stream");r.cipher.close();
            }
        }finally{worker.shutdownNow();}
    }
    public static void main(String[] args)throws Exception{
        pass(SignalCrypto.hex(OnionId.sha3Portable(new byte[0])).equals("a7ffc6f8bf1ed76651c14756a061d662f580ff4de43b49fa82d80a4b80f8434a"),"portable SHA3 known vector");
        Random random=new Random(122);for(int n:new int[]{1,31,135,136,137,300}){byte[] v=new byte[n];random.nextBytes(v);if(!Arrays.equals(OnionId.sha3Portable(v),MessageDigest.getInstance("SHA3-256").digest(v)))throw new AssertionError("SHA3 mismatch");}pass(true,"portable SHA3 matches JCA across block boundaries");
        String oa=randomOnion(),ob=randomOnion(),cap=SignalCrypto.hex(SignalCrypto.random(32));SignalCrypto a=new SignalCrypto(SignalCrypto.generate()),b=new SignalCrypto(SignalCrypto.generate());
        pass(OnionId.validate(oa).equals(oa)&&OnionId.decode(oa).length==35,"v3 onion checksum and version verified");
        reject(()->OnionId.validate("a".repeat(56)),"malformed onion version rejected");
        reject(()->OnionId.validate("example.com"),"clearnet host rejected");
        String wrong=(oa.charAt(0)=='a'?"b":"a")+oa.substring(1);reject(()->OnionId.validate(wrong),"tampered onion checksum rejected");
        String raw=TorInvite.make(b,ob,cap);TorInvite i=TorInvite.parse(raw);pass(i.pub.equals(b.hex)&&i.onion.equals(ob)&&i.cap.equals(cap),"signed private invitation round trip");
        reject(()->TorInvite.parse(raw.replace(cap,SignalCrypto.hex(SignalCrypto.random(32)))),"modified capability invalidates signature");
        reject(()->TorInvite.parse(raw.replace(ob,oa)),"modified onion destination invalidates signature");
        reject(()->TorInvite.parse(raw.replace(b.hex,a.hex)),"identity substitution invalidates signature");
        reject(()->TorInvite.parse(Alias.shortCode(b.code)),"short code cannot trigger public lookup");
        pass(!TorInvite.sameCapability(cap,"-")&&!TorInvite.sameCapability(cap,"0".repeat(64)),"unknown contact needs correct capability");
        BitMatrix qr=new QRCodeWriter().encode(raw,BarcodeFormat.QR_CODE,480,480);int[] px=new int[480*480];for(int y=0;y<480;y++)for(int x=0;x<480;x++)px[y*480+x]=qr.get(x,y)?0xff000000:0xffffffff;
        BinaryBitmap binary=new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(480,480,px)));String decoded;try{decoded=new QRCodeReader().decode(binary,Collections.singletonMap(DecodeHintType.TRY_HARDER,true)).getText();}catch(ReaderException e){decoded=new QRCodeReader().decode(binary,Collections.singletonMap(DecodeHintType.PURE_BARCODE,true)).getText();}pass(TorInvite.parse(decoded).code.equals(i.code),"offline QR invite encoding/decoding");
        byte[] transcript=SignalCrypto.sha(SignalCrypto.bytes("transcript"));
        TorCipher tx=new TorCipher(a,b.hex,transcript,true),rx=new TorCipher(b,a.hex,transcript,false);
        String msg="M "+UUID.randomUUID()+" hello";byte[] sealed=tx.seal(msg);pass(rx.open(sealed).equals(msg),"directional AEAD authenticates text");
        reject(()->rx.open(sealed),"strict sequence rejects replay");
        reject(()->tx.open(sealed),"reflection rejected");
        byte[] second=tx.seal(msg),modified=second.clone();modified[modified.length-1]^=1;reject(()->rx.open(modified),"modified ciphertext rejected");pass(rx.open(second).equals(msg),"failed authentication does not advance receive sequence");
        TorCipher other=new TorCipher(b,a.hex,SignalCrypto.sha(SignalCrypto.bytes("different signed transcript")),false);reject(()->other.open(sealed),"cross-session replay rejected");
        byte[] third=tx.seal(msg);reject(()->rx.open(tx.seal(msg)),"out-of-order record rejected");pass(rx.open(third).equals(msg),"correct next sequence accepted");tx.close();reject(()->tx.seal(msg),"closed session cannot send");rx.close();other.close();
        handshake(a,b,oa,ob,cap,true,false);
        reject(()->handshake(a,b,oa,ob,cap,false,false),"recipient rejection prevents chat");
        reject(()->handshake(a,b,oa,ob,cap,true,true),"unexpected destination key fails authenticated handshake");
        // Exercise SOCKS against a local test endpoint, inspect exact request: address type 3, not DNS lookup or IP.
        ExecutorService executor=Executors.newSingleThreadExecutor();
        try(ServerSocket fake=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            Future<String> got=executor.submit(()->{try(Socket s=fake.accept()){s.setSoTimeout(3000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());byte[] greeting=new byte[3];in.readFully(greeting);if(!Arrays.equals(greeting,new byte[]{5,1,0}))throw new IOException();out.write(new byte[]{5,0});out.flush();if(in.readUnsignedByte()!=5||in.readUnsignedByte()!=1||in.readUnsignedByte()!=0||in.readUnsignedByte()!=3)throw new IOException("not DOMAIN");byte[] host=new byte[in.readUnsignedByte()];in.readFully(host);int port=in.readUnsignedShort();out.write(new byte[]{5,0,0,1,127,0,0,1,0,0});out.flush();return new String(host,StandardCharsets.US_ASCII)+":"+port;}});
            try(Socket sock=SocksOnion.connect(fake.getLocalPort(),ob,3000)){pass(got.get(3,TimeUnit.SECONDS).equals(ob+".onion:9832"),"SOCKS sends literal onion hostname, no system DNS");}
        }finally{executor.shutdownNow();}
        reject(()->SocksOnion.connect(1,"example.com",100),"non-onion destination rejected before connecting");
        reject(()->SocksOnion.connect(0,ob,100),"missing Tor SOCKS port fails closed");
        reject(()->TorControl.parsePort("192.0.2.1:9050"),"non-loopback control endpoint rejected");
        pass(TorControl.parsePort("\"127.0.0.1:12345\"")==12345,"loopback Tor endpoint parsed");
        reject(()->TorHandshake.read(new DataInputStream(new ByteArrayInputStream(new byte[]{0x7f,-1,-1,-1})),16000),"oversized encrypted record blocked before allocation");
        System.out.println("ONION ASSERTIONS: "+checks);
    }
}
