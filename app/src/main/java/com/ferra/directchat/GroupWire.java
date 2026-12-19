package com.ferra.directchat;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
/** Signed immutable roster and signed membership decisions. Message data travels
 * directly between authenticated roster members, never through an administrator. */
final class GroupWire {
    // VG14 is preserved for old groups. VG15 uses an int member count and
    // byte-bounded, paged transfer. The guard is a resource quota, not a member count.
    static final int LEGACY_MEMBERS=8,LEGACY_ROSTER=7000,LEGACY_SYNC=3500;
    static final int MAX_ROSTER=2*1024*1024,MAX_SYNC=4*1024*1024,PART_BYTES=7000;
    static final int MAX_GROUPS=32;
    static final int PENDING=0,ACTIVE=1,DECLINED=2;
    private static final String FEATURE=DeleteWire.FEATURE+"564c3134";
    static final String FEATURE15=FEATURE+"564c3135";
    static String nonce(){return FEATURE15+SignalCrypto.hex(SignalCrypto.random(12));}
    static boolean supportsV15(String n){return supports(n)&&n.startsWith(FEATURE15);}
    static boolean supports(String n){return n!=null&&n.matches("[0-9a-f]{64}")&&n.startsWith(FEATURE);}
    static String code(String id){return "group:"+FileWire.uuid(id);}
    static final class Member {
        final String pub,code,onion,name;
        Member(String pub,String onion,String name){this.pub=TorInvite.checkedPub(pub);this.code=SignalCrypto.toCode(SignalCrypto.unhex(pub,32));this.onion=OnionId.validate(onion);this.name=Alias.name(name);}
    }
    static final class Roster {
        final String id,name,owner,encoded,hash;final boolean extended;
        final Map<String,Member> members;final List<String> memberOrder;final Map<String,Integer> memberIndex;
        Roster(String id,String name,String owner,Map<String,Member> members,String encoded,boolean extended)throws Exception{
            this.extended=extended;this.id=id;this.name=name;this.owner=owner;this.members=Collections.unmodifiableMap(new LinkedHashMap<>(members));this.encoded=encoded;memberOrder=Collections.unmodifiableList(new ArrayList<>(members.keySet()));Map<String,Integer> indices=new HashMap<>();for(int i=0;i<memberOrder.size();i++)indices.put(memberOrder.get(i),i);memberIndex=Collections.unmodifiableMap(indices);
            hash=SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes(encoded)));
        }
        Member member(String code){return members.get(code);}
        boolean contains(String code){return members.containsKey(code);}
    }
    private static byte[] unb64(String s,int max){if(s==null||s.length()>max||!s.matches("[A-Za-z0-9_-]+"))throw new IllegalArgumentException("Invalid group encoding");byte[] b=Base64.getUrlDecoder().decode(s);if(!Base64.getUrlEncoder().withoutPadding().encodeToString(b).equals(s))throw new IllegalArgumentException("Noncanonical group encoding");return b;}
    private static String b64(byte[] b){return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
    static Roster make(SignalCrypto owner,String name,Collection<Member> input)throws Exception{
        name=Alias.name(name);String id=UUID.randomUUID().toString();
        if(input.size()<3)throw new IllegalArgumentException("Seleziona almeno 2 contatti");boolean extended=input.size()>LEGACY_MEMBERS;
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buf)){
            out.writeUTF(extended?"VG15":"VG14");out.writeUTF(id);out.writeUTF(name);out.writeUTF(owner.hex);if(extended)out.writeInt(input.size());else out.writeByte(input.size());
            for(Member m:input){out.writeUTF(m.pub);out.writeUTF(m.onion);out.writeUTF(m.name);if(buf.size()>MAX_ROSTER*3/4-64)throw new IOException("Roster storage quota");}
        }
        byte[] body=buf.toByteArray();buf.write(owner.sign(SignalCrypto.sha(body)));return parse(b64(buf.toByteArray()));
    }
    static Roster parse(String encoded)throws Exception{
        byte[] data=unb64(encoded,MAX_ROSTER);if(data.length<64)throw new IOException("Short roster");
        byte[] body=Arrays.copyOf(data,data.length-64),signature=Arrays.copyOfRange(data,data.length-64,data.length);
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(body))){
            String format=in.readUTF();boolean extended=format.equals("VG15");if(!extended&&!format.equals("VG14")||!extended&&encoded.length()>LEGACY_ROSTER)throw new IOException("Invalid group");String id=FileWire.uuid(in.readUTF()),name=Alias.name(in.readUTF()),pub=TorInvite.checkedPub(in.readUTF());String owner=SignalCrypto.toCode(SignalCrypto.unhex(pub,32));
            int n=extended?in.readInt():in.readUnsignedByte();if(n<3||!extended&&n>LEGACY_MEMBERS||n>in.available()/125)throw new IOException("Group size");Map<String,Member> members=new LinkedHashMap<>();Set<String> onions=new HashSet<>();
            for(int i=0;i<n;i++){Member m=new Member(in.readUTF(),in.readUTF(),in.readUTF());if(members.put(m.code,m)!=null||!onions.add(m.onion))throw new IOException("Duplicate member");}
            if(in.available()!=0||!members.containsKey(owner)||!SignalCrypto.verify(signature,SignalCrypto.sha(body),SignalCrypto.unhex(pub,32)))throw new SecurityException("Invalid group signature");
            return new Roster(id,name,owner,members,encoded,extended);
        }
    }
    /** Receipt sets are compact bitmaps in the encrypted store for VG15
     * rosters. Indices are stable because the signed roster is immutable. */
    static String memberBits(Roster r,Collection<String> codes){
        BitSet bits=new BitSet(r.memberOrder.size());
        for(String code:codes){Integer at=r.memberIndex.get(code);if(at!=null)bits.set(at);}
        byte[] raw=bits.toByteArray();return raw.length==0?"":b64(raw);
    }
    static void readMemberBits(Roster r,String encoded,Set<String> dest)throws Exception{
        if(encoded.isEmpty())return;
        int maxBytes=(r.memberOrder.size()+7)/8;byte[] raw=unb64(encoded,(maxBytes*4+2)/3);
        if(raw.length>maxBytes)throw new IOException("Member bitmap size");BitSet bits=BitSet.valueOf(raw);
        if(bits.length()>r.memberOrder.size()||!b64(bits.toByteArray()).equals(encoded))throw new IOException("Member bitmap");
        for(int i=bits.nextSetBit(0);i>=0;i=bits.nextSetBit(i+1))dest.add(r.memberOrder.get(i));
    }
    static String decision(Roster r,SignalCrypto me,int state)throws Exception{
        if(!r.contains(me.code)||(state!=ACTIVE&&state!=DECLINED))throw new IllegalArgumentException();
        String body="VG14 decision "+r.hash+" "+me.hex+" "+state;
        return me.hex+":"+state+":"+SignalCrypto.hex(me.sign(SignalCrypto.sha(SignalCrypto.bytes(body))));
    }
    static String decisionCode(String encoded){return SignalCrypto.toCode(SignalCrypto.unhex(encoded.substring(0,64),32));}
    static int decisionState(String encoded){return encoded==null?PENDING:encoded.charAt(65)-'0';}
    static String validateDecision(Roster r,String encoded)throws Exception{
        if(encoded==null||!encoded.matches("[0-9a-f]{64}:[12]:[0-9a-f]{128}"))throw new IllegalArgumentException("Decision format");
        String pub=encoded.substring(0,64),code=decisionCode(encoded);if(!r.contains(code))throw new SecurityException("Non-member decision");
        String body="VG14 decision "+r.hash+" "+pub+" "+decisionState(encoded);
        if(!SignalCrypto.verify(SignalCrypto.unhex(encoded.substring(67),64),SignalCrypto.sha(SignalCrypto.bytes(body)),SignalCrypto.unhex(pub,32)))throw new SecurityException("Decision signature");
        return code;
    }
    static boolean mayMerge(int old,int next){return next==ACTIVE&&old==PENDING||next==DECLINED&&old!=DECLINED;}
    static String bundle(Map<String,String> decisions){
        ArrayList<String> entries=new ArrayList<>(decisions.values());Collections.sort(entries);
        return entries.isEmpty()?"-":FileWire.b64(String.join("\n",entries));
    }
    static List<String> unpack(String encoded)throws Exception{
        if(encoded.equals("-"))return Collections.emptyList();
        String raw=new String(unb64(encoded,MAX_SYNC),StandardCharsets.US_ASCII);
        String[] parts=raw.split("\n",-1);
        Set<String> seen=new HashSet<>();for(String p:parts)if(!p.matches("[0-9a-f]{64}:[12]:[0-9a-f]{128}")||!seen.add(p.substring(0,64)))throw new IOException("Invalid decisions");
        return Arrays.asList(parts);
    }
    static String digest(String bundle)throws Exception{return SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes(bundle)));}
    static String localId(String group,String author,String wire)throws Exception{
        byte[] h=SignalCrypto.sha(SignalCrypto.bytes("VG14 local "+FileWire.uuid(group)+" "+author+" "+FileWire.uuid(wire)));
        h[6]=(byte)((h[6]&15)|0x40);h[8]=(byte)((h[8]&63)|0x80);
        ByteBuffer b=ByteBuffer.wrap(h);return new UUID(b.getLong(),b.getLong()).toString();
    }
    static boolean allowed(Roster r,String self,String peer,int selfState,int peerState){
        return r!=null&&!self.equals(peer)&&r.contains(self)&&r.contains(peer)&&selfState==ACTIVE&&peerState==ACTIVE;
    }
    static boolean isControl(String s){return s!=null&&s.startsWith("U ");}
    static String invite(Roster r){if(r.extended)throw new IllegalArgumentException("Paged roster required");return "U I "+r.encoded;}
    static String sync(Roster r,String bundle){if(r.extended||bundle.length()>LEGACY_SYNC)throw new IllegalArgumentException("Paged sync required");return "U S "+r.id+" "+bundle;}
    static String syncAck(String gid,String digest){return "U Y "+FileWire.uuid(gid)+" "+digest;}
    static String text(String gid,String mid,String text){return "U T "+FileWire.uuid(gid)+" "+FileWire.uuid(mid)+" "+text;}
    static String command(String op,String gid,String mid){if(!"KRQDH".contains(op)||op.length()!=1)throw new IllegalArgumentException();return "U "+op+" "+FileWire.uuid(gid)+" "+FileWire.uuid(mid);}

    static boolean partControl(String s){return s!=null&&(s.startsWith("U B ")||s.startsWith("U C "));}
    static boolean needsV15(String s){return partControl(s);}
    /** Chunking preserves the entire existing signature/digest. No roster or
     * membership state is accepted before its complete digest is verified. */
    static final class Part {
        final String type,id,hash,data;final int index,total;
        Part(String type,String id,String hash,int index,int total,String data){this.type=type;this.id=id;this.hash=hash;this.index=index;this.total=total;this.data=data;}
        static Part parse(String frame){
            String[] p=frame.split(" ",-1);if(p.length!=7||!p[0].equals("U")||!p[1].matches("[BC]")||!p[3].matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Part");
            String id=FileWire.uuid(p[2]);int i=Integer.parseInt(p[4]),count=Integer.parseInt(p[5]),max=p[1].equals("B")?MAX_ROSTER:MAX_SYNC;
            if(!p[4].equals(""+i)||!p[5].equals(""+count)||count<1||count>(max+PART_BYTES-1)/PART_BYTES||i<0||i>=count||p[6].isEmpty()||p[6].length()>PART_BYTES||i<count-1&&p[6].length()!=PART_BYTES||!p[6].matches("[A-Za-z0-9_-]+")||(long)(count-1)*PART_BYTES+(i==count-1?p[6].length():1)>max)throw new IllegalArgumentException("Part bounds");
            return new Part(p[1],id,p[3],i,count,p[6]);
        }
    }
    static final class Parts {
        final String type,id,hash,encoded;final int total;
        Parts(String type,String id,String encoded)throws Exception{this.type=type;this.id=FileWire.uuid(id);this.encoded=encoded;if(!type.matches("[BC]")||encoded.isEmpty()||encoded.length()>(type.equals("B")?MAX_ROSTER:MAX_SYNC))throw new IOException("Group data quota");hash=digest(encoded);total=(encoded.length()+PART_BYTES-1)/PART_BYTES;}
        String frame(int index){if(index<0||index>=total)throw new IllegalArgumentException();int at=index*PART_BYTES;return "U "+type+" "+id+" "+hash+" "+index+" "+total+" "+encoded.substring(at,Math.min(encoded.length(),at+PART_BYTES));}
    }
    /** One sequential assembly per kind per session, bounded and restartable.
     * Retries after reconnection start at part zero. */
    static final class Assembly {
        private String id="",hash="",type="";private int next,total;private StringBuilder data;
        void clear(){id=hash=type="";next=total=0;data=null;}
        String add(Part p)throws Exception{
            if(p.index==0){clear();id=p.id;hash=p.hash;type=p.type;total=p.total;data=new StringBuilder(Math.min(total*PART_BYTES,65536));}
            if(data==null||!id.equals(p.id)||!hash.equals(p.hash)||!type.equals(p.type)||total!=p.total||p.index!=next){clear();return null;}
            data.append(p.data);next++;
            if(next!=total)return null;
            String value=data.toString(),expected=hash;clear();if(!digest(value).equals(expected))throw new SecurityException("Chunk digest");return value;
        }
    }
    static void validate(String s){
        try{
            if(!isControl(s)||s.length()>FileWire.MAX_FRAME)throw new IllegalArgumentException();
            String[] p=s.split(" ",5);
            if(partControl(s)){Part.parse(s);return;}
            if(p.length==3&&p[1].equals("I")){unb64(p[2],LEGACY_ROSTER);return;}
            if(p.length<4)throw new IllegalArgumentException();FileWire.uuid(p[2]);
            if(p[1].equals("S")&&p.length==4){if(p[3].length()>LEGACY_SYNC||unpack(p[3]).size()>LEGACY_MEMBERS)throw new IllegalArgumentException();return;}
            if(p[1].equals("Y")&&p.length==4&&p[3].matches("[0-9a-f]{64}"))return;
            if(p[1].equals("T")&&p.length==5){FileWire.uuid(p[3]);if(!p[4].trim().isEmpty()&&SignalCrypto.bytes(p[4]).length<=4096)return;}
            if(p.length==4&&p[1].matches("[KRQDH]")){FileWire.uuid(p[3]);return;}
            throw new IllegalArgumentException();
        }catch(Exception e){throw new IllegalArgumentException("Invalid group frame",e);}
    }
}
