package com.ferra.directchat;
import java.util.*;
import org.json.*;
import java.nio.charset.StandardCharsets;

final class ChatStore {
    static final class Message{
        String id,text; boolean out,delivered,sent,seen,remoteRead,receiptPending,deliveryAttempted;long time;String kind="TEXT",blob="",name="",mime="",hash="";long size;boolean declined;int revocation;String author="",remoteId="";final LinkedHashSet<String> groupAttempted=new LinkedHashSet<>(),groupDelivered=new LinkedHashSet<>(),groupRead=new LinkedHashSet<>(),groupFailed=new LinkedHashSet<>();
        long ownReactionRevision;int ownReaction;final LinkedHashMap<String,ReactionWire.State> reactions=new LinkedHashMap<>();final LinkedHashSet<String> reactionPending=new LinkedHashSet<>();
        boolean attachment(){return !kind.equals("TEXT");}
        String reactionSummary(){int[] counts=new int[ReactionWire.EMOJI.length];if(ownReaction>0)counts[ownReaction]++;for(ReactionWire.State r:reactions.values())if(r.emoji>0)counts[r.emoji]++;StringBuilder b=new StringBuilder();for(int i=1;i<counts.length;i++)if(counts[i]>0)b.append(ReactionWire.EMOJI[i]).append(counts[i]>1?" "+counts[i]:"").append("  ");return b.toString().trim();}
        void readReactions(JSONObject j,Contact c){ownReactionRevision=Math.max(0,j.optLong("reactionRevision",0));ownReaction=j.optInt("ownReaction",0);if(!ReactionWire.valid(ownReaction)||ownReactionRevision==0)ownReaction=0;
            JSONObject r=j.optJSONObject("reactions");if(r!=null){Iterator<String> it=r.keys();while(it.hasNext()&&reactions.size()<4096){String k=it.next();try{if(c.isGroup()?c.group.member(k)==null:!k.equals(c.code))continue;JSONArray v=r.getJSONArray(k);reactions.put(k,new ReactionWire.State(v.getLong(0),v.getInt(1)));}catch(Exception ignored){}}}
            JSONArray pending=j.optJSONArray("reactionPending");if(pending!=null&&ownReactionRevision>0)for(int i=0;i<Math.min(pending.length(),8192);i++){String k=pending.optString(i,"");if(c.isGroup()?c.group.member(k)!=null:k.equals(c.code))reactionPending.add(k);}
        }
        BlobStore.Meta meta(){return new BlobStore.Meta(blob,size,hash);}
        String preview(){if(revocation!=DeleteWire.NONE)return "Messaggio eliminato";if(attachment())return LocationPacket.MIME.equals(mime)?"Posizione":kind.equals("PHOTO")?"Foto":kind.equals("AUDIO")?"Audio":name;if(text.startsWith("CALL:")){String[]p=text.split(":",6);return p.length>=6?p[5]:p[1].equals("V")?"Videochiamata":"Chiamata";}CardCodec c=CardCodec.parse(text);return c!=null?c.title:text;}
        static Message tombstone(Message original,int state){Message m=new Message(original.id,"",original.out,true,original.time);m.seen=true;m.revocation=state;m.author=original.author;m.remoteId=original.remoteId;return m;}
        Message(String i,String t,boolean o,boolean d,long when){id=i;text=t;out=o;delivered=d;sent=d&&o;time=when;}
        JSONObject json(GroupWire.Roster roster)throws Exception{JSONObject j=new JSONObject().put("id",id).put("text",text).put("out",out).put("delivered",delivered).put("time",time).put("kind",kind).put("blob",blob).put("name",name).put("mime",mime).put("hash",hash).put("size",size).put("declined",declined).put("sent",sent).put("deliveryAttempted",deliveryAttempted).put("seen",seen).put("remoteRead",remoteRead).put("receiptPending",receiptPending).put("revocation",revocation).put("author",author).put("remoteId",remoteId);if(roster!=null&&roster.extended){j.put("attemptedBits",GroupWire.memberBits(roster,groupAttempted)).put("deliveredBits",GroupWire.memberBits(roster,groupDelivered)).put("readBits",GroupWire.memberBits(roster,groupRead)).put("failedBits",GroupWire.memberBits(roster,groupFailed));}
        else {j.put("groupAttempted",new JSONArray(groupAttempted)).put("groupDelivered",new JSONArray(groupDelivered)).put("groupRead",new JSONArray(groupRead)).put("groupFailed",new JSONArray(groupFailed));}if(ownReactionRevision>0)j.put("reactionRevision",ownReactionRevision).put("ownReaction",ownReaction).put("reactionPending",new JSONArray(reactionPending));if(!reactions.isEmpty()){JSONObject r=new JSONObject();for(Map.Entry<String,ReactionWire.State> e:reactions.entrySet())r.put(e.getKey(),new JSONArray().put(e.getValue().revision).put(e.getValue().emoji));j.put("reactions",r);}return j;}
    }
    static final class Contact{
        String code,name,identity="",onion="",inviteCap="-",avatar="",avatarHash="",avatarSent="";long avatarSize;int unread;boolean chatVisible=true;final LinkedHashSet<String> deletedIds=new LinkedHashSet<>(),pendingRevokes=new LinkedHashSet<>(),revokedIds=new LinkedHashSet<>();boolean revokeBlocked,groupOnly;String cachedGroupBundle,cachedGroupDigest;void invalidateGroupSync(){cachedGroupBundle=cachedGroupDigest=null;}GroupWire.Roster group;int groupState=GroupWire.PENDING;
        String notificationSound="";
        long ephemeralTimer,lastSeen;
        final LinkedHashMap<String,String> groupDecisions=new LinkedHashMap<>(),groupSyncAcks=new LinkedHashMap<>();
        final LinkedHashMap<String,LinkedHashSet<String>> groupRevokes=new LinkedHashMap<>();
        boolean isGroup(){return group!=null;}
        int memberState(String code){return GroupWire.decisionState(groupDecisions.get(code));}
        final ArrayList<Message> messages=new ArrayList<>();
        Contact(String c,String n){code=c;name=n;}
        long last(){return messages.isEmpty()?0:messages.get(messages.size()-1).time;}
        String preview(){if(isGroup()&&groupState==GroupWire.PENDING)return "Invito al gruppo · tocca per rispondere";if(isGroup()&&groupState==GroupWire.DECLINED)return "Hai lasciato il gruppo";if(messages.isEmpty())return isGroup()?"Gruppo Onion · "+group.members.size()+" partecipanti":"Tocca per iniziare una chat";Message m=messages.get(messages.size()-1);return (m.out?"Tu: ":"")+m.preview();}
    }
    private static void readSet(JSONArray array,Set<String> dest,int max)throws Exception{if(array!=null)for(int i=0;i<Math.min(max,array.length());i++)dest.add(array.getString(i));}
    private static JSONObject map(Map<String,String> input)throws Exception{JSONObject j=new JSONObject();for(Map.Entry<String,String> e:input.entrySet())j.put(e.getKey(),e.getValue());return j;}
    private static JSONObject revokes(Contact c)throws Exception{JSONObject j=new JSONObject();for(Map.Entry<String,LinkedHashSet<String>> e:c.groupRevokes.entrySet())j.put(e.getKey(),c.group!=null&&c.group.extended?GroupWire.memberBits(c.group,e.getValue()):new JSONArray(e.getValue()));return j;}
    final ArrayList<Contact> contacts=new ArrayList<>();
    final Vault vault;
    ChatStore(Vault v)throws Exception{
        this(v,v.get("chats"));
    }
    ChatStore(Vault v,byte[] data)throws Exception{
        vault=v;if(data==null)return;
        JSONArray list=new JSONArray(new String(data,StandardCharsets.UTF_8));
        for(int i=0;i<list.length();i++){JSONObject j=list.getJSONObject(i);
            Contact c=new Contact(j.getString("code"),j.getString("name"));c.identity=j.optString("identity","");c.onion=j.optString("onion","");c.inviteCap=j.optString("inviteCap","-");c.avatar=j.optString("avatar","");c.avatarHash=j.optString("avatarHash","");c.avatarSize=j.optLong("avatarSize",0);c.avatarSent=j.optString("avatarSent","");c.unread=Math.max(0,Math.min(2000,j.optInt("unread",0)));c.name=ContactProfile.storedName(c.code,c.name,j.optBoolean("customName",false),!j.optString("groupRoster","").isEmpty());c.chatVisible=j.optBoolean("chatVisible",true);JSONArray deleted=j.optJSONArray("deletedIds");if(deleted!=null)for(int n=0;n<deleted.length();n++)c.deletedIds.add(deleted.getString(n));
            c.revokeBlocked=j.optBoolean("revokeBlocked",false);JSONArray revokes=j.optJSONArray("pendingRevokes");if(revokes!=null)for(int n=0;n<Math.min(2000,revokes.length());n++){try{c.pendingRevokes.add(FileWire.uuid(revokes.getString(n)));}catch(Exception ignored){}}
            JSONArray revoked=j.optJSONArray("revokedIds");if(revoked!=null)for(int n=0;n<Math.min(DeleteWire.MAX_REVOKED,revoked.length());n++){try{c.revokedIds.add(FileWire.uuid(revoked.getString(n)));}catch(Exception ignored){}}
            c.groupOnly=j.optBoolean("groupOnly",false);c.notificationSound=j.optString("notificationSound","");c.ephemeralTimer=j.optLong("ephemeralTimer",0);c.lastSeen=j.optLong("lastSeen",0);
            String roster=j.optString("groupRoster","");
            if(!roster.isEmpty()){
                c.group=GroupWire.parse(roster);if(!c.code.equals(GroupWire.code(c.group.id)))throw new SecurityException("Invalid stored group");
                c.groupState=Math.max(0,Math.min(2,j.optInt("groupState",0)));c.name=c.group.name;c.onion="";c.groupOnly=false;
                JSONObject decisions=j.optJSONObject("groupDecisions");if(decisions!=null)for(Iterator<String> it=decisions.keys();it.hasNext();){String key=it.next(),decision=decisions.getString(key);if(!key.equals(GroupWire.validateDecision(c.group,decision)))throw new SecurityException("Invalid stored group decision");c.groupDecisions.put(key,decision);}
                JSONObject acks=j.optJSONObject("groupSyncAcks");if(acks!=null)for(Iterator<String> it=acks.keys();it.hasNext();){String key=it.next(),ack=acks.getString(key);if(c.group.contains(key)&&ack.matches("[0-9a-f]{64}"))c.groupSyncAcks.put(key,ack);}
                JSONObject rev=j.optJSONObject("groupRevokes");if(rev!=null)for(Iterator<String> it=rev.keys();it.hasNext()&&c.groupRevokes.size()<2000;){String id=FileWire.uuid(it.next());LinkedHashSet<String> targets=new LinkedHashSet<>();if(c.group.extended&&rev.opt(id) instanceof String)GroupWire.readMemberBits(c.group,rev.getString(id),targets);else readSet(rev.getJSONArray(id),targets,c.group.members.size());targets.retainAll(c.group.members.keySet());if(!targets.isEmpty())c.groupRevokes.put(id,targets);}
            }
            JSONArray arr=j.getJSONArray("messages");
            for(int k=0;k<arr.length();k++){JSONObject m=arr.getJSONObject(k);Message msg=new Message(m.getString("id"),m.getString("text"),m.getBoolean("out"),m.getBoolean("delivered"),m.getLong("time"));msg.kind=m.optString("kind","TEXT");msg.blob=m.optString("blob","");msg.name=m.optString("name","");msg.mime=m.optString("mime","");msg.hash=m.optString("hash","");msg.size=m.optLong("size",0);msg.declined=m.optBoolean("declined",false);msg.sent=msg.out&&m.optBoolean("sent",msg.delivered);msg.deliveryAttempted=OutboxPolicy.attemptedOnLoad(msg.out,m.has("deliveryAttempted"),m.optBoolean("deliveryAttempted",false),msg.sent,msg.delivered);msg.seen=!msg.out&&m.optBoolean("seen",true);msg.remoteRead=msg.out&&msg.delivered&&m.optBoolean("remoteRead",false);msg.receiptPending=!msg.out&&msg.seen&&m.optBoolean("receiptPending",false);msg.author=m.optString("author","");msg.remoteId=m.optString("remoteId","");if(c.isGroup()&&c.group.extended&&m.has("attemptedBits")){GroupWire.readMemberBits(c.group,m.optString("attemptedBits",""),msg.groupAttempted);GroupWire.readMemberBits(c.group,m.optString("deliveredBits",""),msg.groupDelivered);GroupWire.readMemberBits(c.group,m.optString("readBits",""),msg.groupRead);GroupWire.readMemberBits(c.group,m.optString("failedBits",""),msg.groupFailed);}else{readSet(m.optJSONArray("groupAttempted"),msg.groupAttempted,c.isGroup()?c.group.members.size():0);readSet(m.optJSONArray("groupDelivered"),msg.groupDelivered,c.isGroup()?c.group.members.size():0);readSet(m.optJSONArray("groupRead"),msg.groupRead,c.isGroup()?c.group.members.size():0);readSet(m.optJSONArray("groupFailed"),msg.groupFailed,c.isGroup()?c.group.members.size():0);}msg.revocation=Math.max(0,Math.min(3,m.optInt("revocation",0)));if(msg.revocation!=DeleteWire.NONE){msg=Message.tombstone(msg,msg.revocation);}else msg.readReactions(m,c);c.messages.add(msg);}
            int legacyUnread=c.unread;
            for(int k=arr.length()-1;k>=0;k--){Message msg=c.messages.get(k);if(msg.out)continue;if(msg.revocation==DeleteWire.NONE&&!arr.getJSONObject(k).has("seen")&&legacyUnread>0){msg.seen=false;legacyUnread--;} }
            c.unread=0;for(Message msg:c.messages)if(!msg.out&&!msg.seen)c.unread++;
            contacts.add(c);
        }
    }
    Contact find(String code){for(Contact c:contacts)if(c.code.equals(code))return c;return null;}
    void save()throws Exception{
        JSONArray list=new JSONArray();for(Contact c:contacts){JSONArray arr=new JSONArray();for(Message m:c.messages)arr.put(m.json(c.group));
            list.put(new JSONObject().put("code",c.code).put("name",c.name).put("identity",c.identity).put("onion",c.onion).put("inviteCap",c.inviteCap).put("avatar",c.avatar).put("avatarHash",c.avatarHash).put("avatarSize",c.avatarSize).put("avatarSent",c.avatarSent).put("chatVisible",c.chatVisible).put("unread",c.unread).put("deletedIds",new JSONArray(c.deletedIds)).put("pendingRevokes",new JSONArray(c.pendingRevokes)).put("revokeBlocked",c.revokeBlocked).put("revokedIds",new JSONArray(c.revokedIds)).put("groupOnly",c.groupOnly).put("groupRoster",c.isGroup()?c.group.encoded:"").put("groupState",c.groupState).put("groupDecisions",map(c.groupDecisions)).put("groupSyncAcks",map(c.groupSyncAcks)).put("groupRevokes",revokes(c)).put("notificationSound",c.notificationSound).put("ephemeralTimer",c.ephemeralTimer).put("lastSeen",c.lastSeen).put("messages",arr));
        }
        vault.put("chats",SignalCrypto.bytes(list.toString()));
    }
}
