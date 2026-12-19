package com.ferra.directchat;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Local bounded inspection. No file execution, extraction to disk or network lookup. */
final class DeepScanner {
    enum Verdict { CLEAN, MALICIOUS, SUSPICIOUS, UNSCANNABLE }
    static final class Result {
        final Verdict verdict; final String reason;
        Result(Verdict v,String r){verdict=v;reason=r;}
        boolean clean(){return verdict==Verdict.CLEAN;}
    }
    static final Result CLEAN=new Result(Verdict.CLEAN,"Nessun indicatore rilevato");
    static Result unavailable(String reason){return new Result(Verdict.UNSCANNABLE,reason);}
    interface Source { InputStream open() throws Exception; }
    static final long EXPANDED=128L*1024*1024, NESTED=8L*1024*1024,NESTED_GZIP=24L*1024*1024;
    static final int MAX_DEPTH=3, MAX_ENTRIES=512, MAX_PACK=1024*1024;
    // Hex literal signatures, like NDB definitions; no test-file bytes embedded
    // verbatim inside the scanner's own DEX. Decoded before matching.
    private static final String EICAR_HEX="58354f2150254041505b345c505a58353428505e2937434329377d2445494341522d5354414e444152442d414e544956495255532d544553542d46494c452124482b482a";
    private static final String[] MARKERS_HEX={"2f6a617661736372697074","2f6f70656e616374696f6e","2f6c61756e6368","76626170726f6a6563742e62696e","706f7765727368656c6c","777363726970742e7368656c6c","616e64726f69642e7065726d697373696f6e2e73656e645f736d73","616e64726f69642e7065726d697373696f6e2e62696e645f6163636573736962696c6974795f73657276696365","616e64726f69642e7065726d697373696f6e2e726571756573745f696e7374616c6c5f7061636b61676573"};
    private static byte[] decodePattern(String hex){return SignalCrypto.unhex(hex,hex.length()/2);}
    static final class Pack {
        final Set<String> hashes; final List<byte[]> patterns; final int skipped;
        Pack(Set<String> h,List<byte[]> p,int s){hashes=Collections.unmodifiableSet(h);patterns=Collections.unmodifiableList(p);skipped=s;}
        static final Pack EMPTY=new Pack(Collections.emptySet(),Collections.emptyList(),0);
    }
    /** Supports only literal any-offset all-file NDB and exact SHA-256 HSB records. */
    static Pack parsePack(byte[] raw)throws IOException{
        if(raw.length==0||raw.length>MAX_PACK)throw new IOException("Dimensione firme non valida");
        Set<String> hashes=new HashSet<>();List<byte[]> patterns=new ArrayList<>();int skipped=0,total=0;
        for(String line:new String(raw,StandardCharsets.UTF_8).split("\\r?\\n")){
            line=line.trim();if(line.isEmpty()||line.startsWith("#"))continue;
            String[] a=line.split(":",-1);
            if(a.length==3&&a[0].matches("(?i)[0-9a-f]{64}")&&a[1].matches("[0-9]+|\\*")&&!a[2].isEmpty()){
                hashes.add(a[0].toLowerCase(Locale.ROOT));if(hashes.size()>12000)throw new IOException("Troppe firme");
            }else if(a.length==4&&!a[0].isEmpty()&&a[1].equals("0")&&a[2].equals("*")&&a[3].matches("(?i)(?:[0-9a-f]{2}){12,512}")){
                byte[] p=new byte[a[3].length()/2];for(int i=0;i<p.length;i++)p[i]=(byte)Integer.parseInt(a[3].substring(i*2,i*2+2),16);
                total+=p.length;if(total>32768||patterns.size()>=256)throw new IOException("Troppe firme di contenuto");patterns.add(p);
            }else skipped++;
        }
        if(hashes.isEmpty()&&patterns.isEmpty())throw new IOException("Nessuna firma compatibile");
        return new Pack(hashes,patterns,skipped);
    }
    /** Small sparse Aho-Corasick automaton; immutable after construction. */
    private static final class Matcher {
        final int[] head,next,go,symbol,fail,hit,root=new int[256];int nodes=1,edges=0;
        Matcher(List<byte[]> patterns){int cap=1;for(byte[] p:patterns)cap+=p.length;
            head=new int[cap];Arrays.fill(root,-1);Arrays.fill(head,-1);next=new int[cap];go=new int[cap];symbol=new int[cap];fail=new int[cap];hit=new int[cap];
            for(int i=0;i<patterns.size();i++){int n=0;for(byte b:patterns.get(i)){int s=b&255,m=edge(n,s);if(m<0){m=nodes++;int e=edges++;symbol[e]=s;go[e]=m;next[e]=head[n];head[n]=e;if(n==0)root[s]=m;}n=m;}hit[n]|=1<<(Math.min(i,30));}
            int[] q=new int[nodes];int start=0,end=0;for(int e=head[0];e>=0;e=next[e])q[end++]=go[e];
            while(start<end){int n=q[start++];for(int e=head[n];e>=0;e=next[e]){int m=go[e],f=fail[n],x=edge(f,symbol[e]);while(x<0&&f!=0){f=fail[f];x=edge(f,symbol[e]);}fail[m]=x<0?0:x;hit[m]|=hit[fail[m]];q[end++]=m;}}
        }
        int edge(int n,int s){if(n==0)return root[s];for(int e=head[n];e>=0;e=next[e])if(symbol[e]==s)return go[e];return -1;}
        int step(int n,int s){int x=edge(n,s);while(x<0&&n!=0){n=fail[n];x=edge(n,s);}return x<0?0:x;}
    }
    static final class Definitions {
        final Set<String> remote,local;final Matcher signatures,markers;
        Definitions(Set<String> remote,Pack pack){
            this.remote=remote;local=pack.hashes;
            List<byte[]> p=new ArrayList<>();p.add(decodePattern(EICAR_HEX));p.addAll(pack.patterns);signatures=new Matcher(p);
            p=new ArrayList<>();for(String m:MARKERS_HEX)p.add(decodePattern(m));markers=new Matcher(p);
        }
        boolean bad(String hash){return ProtectionRules.badHash(hash,remote)||local.contains(hash);}
    }
    private final Definitions defs;private final boolean strict;private final long deadline;private long expanded;private int entries;
    private DeepScanner(Definitions d,boolean strict){defs=d;this.strict=strict;deadline=System.nanoTime()+35_000_000_000L;}
    static Result scan(Source source, String knownHash,Definitions defs,boolean strict){
        return scan(source,knownHash,defs,strict,"","");
    }
    static Result scan(Source source,String knownHash,Definitions defs,boolean strict,String name,String mime){
        if(knownHash!=null&&defs.bad(knownHash))return new Result(Verdict.MALICIOUS,"Hash presente nelle firme");
        try{return new DeepScanner(defs,strict).file(source,0,false,name,mime);}
        catch(Abort a){return a.result;}
        catch(Exception|OutOfMemoryError e){return unavailable("File non ispezionabile o danneggiato");}
    }
    private static final class Abort extends IOException{
        final Result result;Abort(Result r){result=r;}
    }
    private static void stop(Verdict v,String r)throws Abort{throw new Abort(new Result(v,r));}
    private void budget(int n,boolean unpacked)throws Abort{
        if(Thread.currentThread().isInterrupted()||System.nanoTime()>deadline)stop(Verdict.UNSCANNABLE,"Tempo massimo di scansione raggiunto");
        if(unpacked&&(expanded+=n)>EXPANDED)stop(Verdict.UNSCANNABLE,"Limite decompressione raggiunto");
    }
    private static boolean starts(byte[] h,int n,int... b){if(n<b.length)return false;for(int i=0;i<b.length;i++)if((h[i]&255)!=b[i])return false;return true;}
    // 1 ZIP, 2 GZIP, 3 unsupported container, 0 ordinary.
    private static int type(byte[] h,int n){
        if(starts(h,n,80,75,3,4)||starts(h,n,80,75,5,6)||starts(h,n,80,75,7,8))return 1;
        if(starts(h,n,31,139))return 2;
        if(starts(h,n,82,97,114,33)||starts(h,n,55,122,188,175,39,28)||starts(h,n,66,90,104)||starts(h,n,253,55,122,88,90,0)||starts(h,n,77,83,67,70)||n>262&&h[257]=='u'&&h[258]=='s'&&h[259]=='t'&&h[260]=='a'&&h[261]=='r')return 3;
        return 0;
    }
    private static boolean has(int mask,int i){return (mask&(1<<i))!=0;}
    /** Classify text without running an archive parser or sending text elsewhere. */
    static boolean badText(String text,Definitions d){
        if(text==null||text.length()>32768)return false;
        byte[] raw=text.getBytes(StandardCharsets.UTF_8);int n=0;
        for(byte b:raw){n=d.signatures.step(n,b&255);if(d.signatures.hit[n]!=0)return true;}
        try{return d.bad(SignalCrypto.hex(SignalCrypto.sha(raw)));}catch(java.security.GeneralSecurityException e){return false;}
    }
    private static final class NestedData {
        private static final int BLOCK=65536;
        final long limit;final ArrayList<byte[]> blocks=new ArrayList<>();int size;
        NestedData(long limit){this.limit=limit;}
        void write(byte[] bytes,int n)throws IOException{
            if((long)size+n>limit)throw new IOException("Nested archive limit");
            int off=0;while(off<n){int at=size%BLOCK;if(at==0)blocks.add(new byte[BLOCK]);int count=Math.min(n-off,BLOCK-at);System.arraycopy(bytes,off,blocks.get(size/BLOCK),at,count);size+=count;off+=count;}
        }
        InputStream open(){return new InputStream(){
            int pos;
            @Override public int read(){if(pos>=size)return -1;int value=blocks.get(pos/BLOCK)[pos%BLOCK]&255;pos++;return value;}
            @Override public int read(byte[] b,int off,int len){if(len==0)return 0;if(pos>=size)return -1;int total=Math.min(len,size-pos),remaining=total;while(remaining>0){int at=pos%BLOCK,n=Math.min(remaining,BLOCK-at);System.arraycopy(blocks.get(pos/BLOCK),at,b,off,n);off+=n;pos+=n;remaining-=n;}return total;}
        };}
        void clear(){for(byte[] b:blocks)Arrays.fill(b,(byte)0);blocks.clear();size=0;}
    }
    private final class Raw {
        final byte[] head=new byte[512],tail=new byte[65557];int headN,tailN,tailPos,flags,kind,zipEntries;long size,zipOffset,zipSize;String hash;
        void read(InputStream in,boolean unpacked,NestedData copy)throws Exception{
            byte[] buf=new byte[16384];MessageDigest sha=MessageDigest.getInstance("SHA-256");int s=0,m=0,n;
            while((n=in.read(buf))!=-1){if(n==0){budget(0,unpacked);continue;}budget(n,unpacked);size+=n;
                if(size>BlobStore.MAX)stop(Verdict.UNSCANNABLE,"File espanso troppo grande");
                if(copy!=null){if(size>copy.limit)stop(Verdict.UNSCANNABLE,"Archivio annidato troppo grande");copy.write(buf,n);}
                if(headN<head.length){int k=Math.min(n,head.length-headN);System.arraycopy(buf,0,head,headN,k);headN+=k;}
                sha.update(buf,0,n);
                for(int i=0;i<n;i++){int b=buf[i]&255;s=defs.signatures.step(s,b);if(defs.signatures.hit[s]!=0)stop(Verdict.MALICIOUS,"Firma di contenuto rilevata");
                    m=defs.markers.step(m,b>='A'&&b<='Z'?b+32:b);flags|=defs.markers.hit[m];
                }
                int first=Math.min(n,tail.length-tailPos);System.arraycopy(buf,0,tail,tailPos,first);
                if(n>first)System.arraycopy(buf,first,tail,0,n-first);
                tailPos=(tailPos+n)%tail.length;tailN=Math.min(tail.length,tailN+n);
            }
            hash=SignalCrypto.hex(sha.digest());if(defs.bad(hash))stop(Verdict.MALICIOUS,"Hash presente nelle firme");
            kind=type(head,headN);
            boolean pdf=starts(head,headN,37,80,68,70);
            if(pdf&&(has(flags,2)||has(flags,0)&&has(flags,1)))stop(Verdict.SUSPICIOUS,"PDF con azioni automatiche");
            if(has(flags,6)&&has(flags,7)&&has(flags,8))stop(Verdict.SUSPICIOUS,"Indicatori di permessi Android ad alto rischio");
            if((has(flags,3)||has(flags,5))&&has(flags,4))stop(Verdict.SUSPICIOUS,"Indicatori di macro o script attivi");
            if(strict&&(starts(head,headN,77,90)||starts(head,headN,127,69,76,70)||starts(head,headN,35,33)||has(flags,3)||has(flags,0)))stop(Verdict.SUSPICIOUS,"Contenuto eseguibile o attivo (modalità rigorosa)");
            if(kind==3)stop(Verdict.UNSCANNABLE,"Formato archivio non supportato");
            if(kind==1){if(headN>7&&(head[6]&1)!=0)stop(Verdict.UNSCANNABLE,"Archivio cifrato");if(!zipEnd())stop(Verdict.UNSCANNABLE,"Archivio ZIP incompleto o non standard");}
        }
        int endByte(int i){return tail[(tailPos-tailN+i+tail.length)%tail.length]&255;}
        int u16(int i){return endByte(i)|endByte(i+1)<<8;}
        long u32(int i){return (long)u16(i)|((long)u16(i+2)<<16);}
        boolean zipEnd(){for(int i=tailN-22;i>=0;i--)if(endByte(i)==80&&endByte(i+1)==75&&endByte(i+2)==5&&endByte(i+3)==6&&i+22+u16(i+20)==tailN)
            {zipEntries=u16(i+10);zipSize=u32(i+12);zipOffset=u32(i+16);
            return u16(i+4)==0&&u16(i+6)==0&&u16(i+8)==zipEntries&&zipEntries<=MAX_ENTRIES&&zipOffset+zipSize==size-tailN+i;}return false;}
    }
    private Result file(Source source,int depth,boolean unpacked,String name,String mime)throws Exception{
        Raw r=new Raw();try(InputStream in=source.open()){r.read(in,unpacked,null);}
        String lower=name.toLowerCase(Locale.ROOT);
        if(strict&&lower.matches(".*\\.(apk|apks|xapk|exe|dll|msi|bat|cmd|ps1|vbs|js|jar|sh|scr|com|dex|docm|xlsm|pptm)$"))
            stop(Verdict.SUSPICIOUS,"Estensione eseguibile o attiva (modalità rigorosa)");
        if((lower.matches(".*\\.(zip|apk|apks|xapk|jar|docx|xlsx|pptx|docm|xlsm|pptm|odt|ods|odp|epub)$")||mime.equals("application/zip")||mime.equals("application/vnd.android.package-archive"))&&r.kind!=1)
            stop(Verdict.UNSCANNABLE,"Archivio dichiarato non riconosciuto");
        if((lower.matches(".*\\.(gz|tgz|rar|7z|tar|bz2|xz|cab)$")||mime.equals("application/gzip"))&&r.kind==0)
            stop(Verdict.UNSCANNABLE,"Formato compresso dichiarato non riconosciuto");
        if(r.kind!=0){List<CentralEntry> directory=r.kind==1?directory(source,r):Collections.emptyList();try(InputStream in=source.open()){container(in,r.kind,depth,directory);}}
        if(strict&&r.kind==0&&starts(r.head,r.headN,100,101,120,10))stop(Verdict.SUSPICIOUS,"Bytecode Android (modalità rigorosa)");
        return CLEAN;
    }
    private void member(InputStream stream,int depth)throws Exception{
        if(++entries>MAX_ENTRIES)stop(Verdict.UNSCANNABLE,"Troppe voci nell'archivio");
        PushbackInputStream in=new PushbackInputStream(stream,512);
        byte[] h=new byte[512];int n=0;while(n<h.length){budget(0,true);int k=in.read(h,n,h.length-n);if(k<0)break;if(k>0)n+=k;}in.unread(h,0,n);
        int kind=type(h,n);Raw r=new Raw();NestedData copy=kind==1||kind==2?new NestedData(kind==2?NESTED_GZIP:NESTED):null;
        try{r.read(in,true,copy);
            if(copy!=null){List<CentralEntry> directory=kind==1?directory(copy::open,r):Collections.emptyList();try(InputStream stored=copy.open()){container(stored,kind,depth,directory);}}
        }finally{if(copy!=null)copy.clear();}
    }
    private static final class CentralEntry {
        final String name;final long crc,size,compressed,offset;final int method;
        CentralEntry(String n,long c,long s,long z,long o,int m){name=n;crc=c;size=s;compressed=z;offset=o;method=m;}
    }
    private void skip(InputStream in,long bytes)throws Exception{
        byte[] b=new byte[8192];while(bytes>0){budget(0,false);int n=in.read(b,0,(int)Math.min(bytes,b.length));if(n<0)throw new EOFException();bytes-=n;}
    }
    private static int little16(byte[] b,int at){return (b[at]&255)|((b[at+1]&255)<<8);}
    private static long little32(byte[] b,int at){return (long)little16(b,at)|((long)little16(b,at+2)<<16);}
    private List<CentralEntry> directory(Source source,Raw r)throws Exception{
        if(r.zipEntries==0||r.zipSize>4L*1024*1024)stop(Verdict.UNSCANNABLE,"Indice ZIP non supportato");
        InputStream selected;
        if(r.zipOffset>=r.size-r.tailN){
            byte[] b=new byte[(int)r.zipSize];int at=(int)(r.zipOffset-r.size+r.tailN);for(int i=0;i<b.length;i++)b[i]=(byte)r.endByte(at+i);selected=new ByteArrayInputStream(b);
        }else{selected=source.open();try{skip(selected,r.zipOffset);}catch(Exception ex){selected.close();throw ex;}}
        try(DataInputStream in=new DataInputStream(selected)){
            List<CentralEntry> records=new ArrayList<>();Set<String> names=new HashSet<>();long used=0,previous=-1;
            for(int i=0;i<r.zipEntries;i++){
                budget(0,false);byte[] f=new byte[46];in.readFully(f);used+=f.length;
                if(little32(f,0)!=0x02014b50L)stop(Verdict.UNSCANNABLE,"Indice ZIP danneggiato");
                int flags=little16(f,8),method=little16(f,10),nameLen=little16(f,28),extra=little16(f,30),comment=little16(f,32);
                long crc=little32(f,16),compressed=little32(f,20),size=little32(f,24),offset=little32(f,42);
                if((flags&1)!=0||little16(f,34)!=0||nameLen<1||nameLen>1024||size>BlobStore.MAX||compressed>BlobStore.MAX||offset<=previous||offset>=r.zipOffset||(i==0&&offset!=0)||(method!=0&&method!=8)||used+nameLen+extra+comment>r.zipSize)
                    stop(Verdict.UNSCANNABLE,"Indice ZIP non supportato o cifrato");
                byte[] name=new byte[nameLen];in.readFully(name);String n=new String(name,StandardCharsets.UTF_8);
                if(!Arrays.equals(n.getBytes(StandardCharsets.UTF_8),name)||!names.add(n))stop(Verdict.UNSCANNABLE,"Nomi ZIP ambigui");
                skip(in,(long)extra+comment);used+=nameLen+extra+comment;previous=offset;records.add(new CentralEntry(n,crc,size,compressed,offset,method));
            }
            if(used!=r.zipSize)stop(Verdict.UNSCANNABLE,"Indice ZIP incoerente");
            return records;
        }
    }
    private void container(InputStream stream,int kind,int depth,List<CentralEntry> directory)throws Exception{
        if(depth>=MAX_DEPTH)stop(Verdict.UNSCANNABLE,"Troppi archivi annidati");
        budget(0,false);
        if(kind==2){try(GZIPInputStream gzip=new GZIPInputStream(stream)){member(gzip,depth+1);}return;}
        if(kind!=1)stop(Verdict.UNSCANNABLE,"Formato non supportato");
        try(ZipInputStream zip=new ZipInputStream(stream)){
            ZipEntry e;int count=0;boolean apkManifest=false,dex=false;
            while((e=zip.getNextEntry())!=null){budget(0,false);if(++count>directory.size())stop(Verdict.UNSCANNABLE,"Indice ZIP incoerente");
                CentralEntry expected=directory.get(count-1);
                if(!expected.name.equals(e.getName())||expected.method!=e.getMethod())stop(Verdict.UNSCANNABLE,"Metadati ZIP incoerenti");
                String name=e.getName().replace('\\','/');if(name.startsWith("/")||name.matches("^[A-Za-z]:.*")||Arrays.asList(name.split("/")).contains("..")||name.indexOf(0)>=0)stop(Verdict.SUSPICIOUS,"Percorso anomalo nell'archivio");
                apkManifest|=name.equals("AndroidManifest.xml");dex|=name.matches("classes[0-9]*\\.dex");
                if(e.getSize()>BlobStore.MAX)stop(Verdict.UNSCANNABLE,"Voce archivio troppo grande");
                member(zip,depth+1);zip.closeEntry();
                if(e.getSize()!=expected.size||e.getCompressedSize()!=expected.compressed||e.getCrc()!=expected.crc)stop(Verdict.UNSCANNABLE,"Dati ZIP incoerenti");
            }
            if(count==0||count!=directory.size())stop(Verdict.UNSCANNABLE,"Archivio ZIP vuoto o non leggibile");
            if(strict&&apkManifest&&dex)stop(Verdict.SUSPICIOUS,"Applicazione Android (modalità rigorosa)");
        }
    }
}
