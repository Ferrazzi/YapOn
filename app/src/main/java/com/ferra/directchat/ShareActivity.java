package com.ferra.directchat;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Android share receiver. No read/import/send until the user expressly selects a destination. */
public final class ShareActivity extends Activity {
    private ChatRuntime runtime;
    private final LinkedHashSet<Uri> uris=new LinkedHashSet<>();
    private List<String> texts=Collections.emptyList();
    private String raw="",declaredMime="",query="";
    private boolean secure=true,busy=false,committed=false,night;
    private volatile boolean cancelled;
    private LinearLayout root;
    private final android.util.LruCache<String,android.graphics.Bitmap> avatars=new android.util.LruCache<>(48);
    private final java.util.concurrent.ExecutorService avatarWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private View avatar(ChatStore.Contact c){
        if(c.isGroup()){Glyph g=new Glyph(this,"contacts",accent);g.setBackground(shape(night?0xff244C4B:0xffC9F0E7,30));return g;}
        String n=c.name.trim();TextView fallback=label(n.isEmpty()?"Y":new String(Character.toChars(n.codePointAt(0))).toUpperCase(Locale.ROOT),18,night?0xff92EADF:0xff005F61,true);fallback.setGravity(Gravity.CENTER);fallback.setBackground(shape(night?0xff244C4B:0xffC9F0E7,30));
        if(c.avatar.isEmpty())return fallback;
        FrameLayout frame=new FrameLayout(this);frame.addView(fallback,new FrameLayout.LayoutParams(-1,-1));
        android.widget.ImageView picture=new android.widget.ImageView(this);picture.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);picture.setBackground(shape(surface,32));picture.setClipToOutline(true);picture.setVisibility(View.INVISIBLE);frame.addView(picture,new FrameLayout.LayoutParams(-1,-1));
        String id=c.avatar;android.graphics.Bitmap cached=avatars.get(id);if(cached!=null){picture.setImageBitmap(cached);picture.setVisibility(View.VISIBLE);return frame;}
        try{BlobStore.Meta m=new BlobStore.Meta(id,c.avatarSize,c.avatarHash);avatarWorker.execute(()->{try{byte[] bytes=runtime.blobs.small(m,FileWire.AVATAR_LIMIT);android.graphics.Bitmap bmp=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);Arrays.fill(bytes,(byte)0);if(bmp!=null)main.post(()->{if(!isDestroyed()){avatars.put(id,bmp);picture.setImageBitmap(bmp);picture.setVisibility(View.VISIBLE);}});}catch(Exception|OutOfMemoryError ignored){}});}catch(Exception ignored){}
        return frame;
    }
    private EditText search;
    private ProgressBar importBar;private TextView importLabel;
    private int bg,surface,ink,muted,edge,accent;
    private final Handler main=new Handler(Looper.getMainLooper());
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        try{
            parse(getIntent());runtime=ChatRuntime.get(this);
            byte[] pref=runtime.vault.get("private_screen");secure=pref==null||pref.length!=1||pref[0]!=0;
            if(!secure)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            if(runtime.backupBusy){fail("Attendi il completamento del backup o ripristino.",false);return;}
            if(!runtime.profileConfirmed){fail("Prima configura il tuo profilo YapOn, poi ripeti la condivisione.",true);return;}
            render();
        }catch(Exception|LinkageError e){fail("Condivisione non valida o non autorizzata. Apri il contenuto nell'app originale e riprova.",false);}
    }
    private void parse(Intent i){
        if(i==null||!(Intent.ACTION_SEND.equals(i.getAction())||Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())))throw new IllegalArgumentException();
        declaredMime=ShareRules.mime(i.getType());
        Object data=i.getExtras()==null?null:i.getExtras().get(Intent.EXTRA_STREAM);
        if(data instanceof Uri)addUri((Uri)data);
        else if(data instanceof ArrayList){for(Object u:(ArrayList<?>)data){if(!(u instanceof Uri))throw new IllegalArgumentException();addUri((Uri)u);}}
        else if(data!=null)throw new IllegalArgumentException();
        CharSequence value=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
        ClipData clip=i.getClipData();
        if(clip!=null){
            if(clip.getItemCount()>ShareRules.MAX_FILES+1)throw new IllegalArgumentException();
            for(int j=0;j<clip.getItemCount();j++){ClipData.Item item=clip.getItemAt(j);if(item.getUri()!=null)addUri(item.getUri());if(value==null&&item.getText()!=null)value=item.getText();}
        }
        if(value==null&&uris.isEmpty())value=i.getCharSequenceExtra(Intent.EXTRA_SUBJECT);
        if(value!=null){if(value.length()>ShareRules.MAX_TEXT)throw new IllegalArgumentException();raw=value.toString();}
        texts=ShareRules.splitText(raw);if(texts.isEmpty()&&uris.isEmpty())throw new IllegalArgumentException();
    }
    private void addUri(Uri u){
        if(!readAllowed(u))throw new SecurityException("No read grant");uris.add(u);if(uris.size()>ShareRules.MAX_FILES)throw new IllegalArgumentException();
    }
    private boolean readAllowed(Uri u){
        if(u==null||!ShareRules.allowedUri(u.getScheme(),u.getAuthority(),getPackageName()))return false;
        android.content.pm.ProviderInfo provider=getPackageManager().resolveContentProvider(u.getAuthority(),0);
        if(provider!=null&&getPackageName().equals(provider.packageName))return false;
        return checkUriPermission(u,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)==PackageManager.PERMISSION_GRANTED;
    }
    private void colors(){
        night=VeyloDialogs.dark(this);bg=night?0xff101D29:0xffF7F9FA;surface=night?0xff192936:Color.WHITE;
        ink=night?0xffEAF2F5:0xff15243C;muted=night?0xffA9BBC4:0xff52656D;edge=night?0xff30424E:0xffE3E9EA;accent=night?0xff48D2C7:0xff007D81;
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView label(String t,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(Typeface.create("sans-serif-medium",0));return v;}
    private void render(){
        colors();root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(bg);root.setFocusableInTouchMode(true);setContentView(root);root.requestFocus();
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(10),dp(10),dp(14),dp(8));
        Glyph back=new Glyph(this,"back",ink);back.setContentDescription("Annulla condivisione");back.setOnClickListener(v->finish());header.addView(back,new LinearLayout.LayoutParams(dp(42),dp(48)));
        header.addView(label("Condividi con YapOn",20,ink,true),new LinearLayout.LayoutParams(0,-2,1));root.addView(header);
        TextView preview=label((uris.isEmpty()?"":uris.size()+" allegat"+(uris.size()==1?"o":"i"))+(raw.isEmpty()?"":(uris.isEmpty()?"":"\n")+raw),14,ink,false);
        preview.setMaxLines(4);preview.setEllipsize(TextUtils.TruncateAt.END);preview.setPadding(dp(14),dp(10),dp(14),dp(10));preview.setBackground(shape(surface,14));LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.setMargins(dp(16),dp(2),dp(16),dp(10));root.addView(preview,pp);
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(15);search.setTextColor(ink);search.setHintTextColor(muted);search.setHint("Cerca chat o contatto");search.setPadding(dp(16),0,dp(16),0);search.setBackground(shape(night?0xff24353F:0xffE6EEEF,24));search.setText(query);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(46));sp.setMargins(dp(16),0,dp(16),dp(8));root.addView(search,sp);
        TextView section=label("Tocca un contatto per inviare",13,muted,true);section.setPadding(dp(18),dp(5),dp(18),dp(10));root.addView(section);
        ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(edge));list.setDividerHeight(0);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        ArrayList<ChatStore.Contact> choices=new ArrayList<>();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return choices.size();}public Object getItem(int i){return choices.get(i);}public long getItemId(int i){return i;}
            public View getView(int pos,View old,ViewGroup parent){
                ChatStore.Contact c=choices.get(pos);LinearLayout item=new LinearLayout(ShareActivity.this);item.setGravity(Gravity.CENTER_VERTICAL);item.setPadding(dp(16),dp(8),dp(16),dp(8));item.setMinimumHeight(dp(72));
                item.addView(avatar(c),new LinearLayout.LayoutParams(dp(51),dp(51)));
                LinearLayout details=new LinearLayout(ShareActivity.this);details.setOrientation(LinearLayout.VERTICAL);details.setPadding(dp(12),0,dp(8),0);details.addView(label(c.name,16,ink,true));details.addView(label(c.isGroup()?"Gruppo":Alias.shortCode(c.code),12,muted,false));item.addView(details,new LinearLayout.LayoutParams(0,-2,1));item.addView(label("›",24,muted,false));
                return item;
            }
        };
        list.setAdapter(adapter);
        Runnable update=()->{choices.clear();String q=query.trim().toLowerCase(Locale.ROOT);for(ChatStore.Contact c:runtime.store.contacts)if(eligible(c)&&(c.name.toLowerCase(Locale.ROOT).contains(q)||!c.isGroup()&&Alias.shortCode(c.code).contains(q)))choices.add(c);choices.sort((a,b)->{int cmp=Long.compare(b.last(),a.last());return cmp!=0?cmp:a.name.compareToIgnoreCase(b.name);});adapter.notifyDataSetChanged();section.setText(choices.isEmpty()?"Nessun contatto disponibile":"Tocca il destinatario per inviare · "+choices.size());};
        list.setOnItemClickListener((p,v,pos,id)->confirm(choices.get(pos)));
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int c,int after){}public void onTextChanged(CharSequence t,int a,int b,int c){query=t.toString();update.run();}public void afterTextChanged(Editable e){}});
        update.run();
    }
    private boolean eligible(ChatStore.Contact c){return runtime.store.find(c.code)==c&&!c.groupOnly&&(c.isGroup()?c.groupState==GroupWire.ACTIVE:!c.onion.isEmpty());}
    private void confirm(ChatStore.Contact c){
        if(busy||runtime.backupBusy||!eligible(c))return;
        if(!ShareRules.capacity(c.messages.size(),texts.size(),uris.size())){Toast.makeText(this,"Limite della conversazione raggiunto.",Toast.LENGTH_LONG).show();return;}
        if(search!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(search.getWindowToken(),0);
        startImport(c);
    }
    private void startImport(ChatStore.Contact c){
        if(busy||runtime.backupBusy||!eligible(c))return;busy=true;runtime.externalImports++;
        root.removeAllViews();LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER);box.setPadding(dp(24),dp(24),dp(24),dp(24));importBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);importBar.setMax(1000);importBar.setIndeterminate(true);
        importBar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));box.addView(importBar,new LinearLayout.LayoutParams(-1,dp(12)));
        importLabel=label("Preparazione sicura…",16,ink,true);importLabel.setPadding(0,dp(16),0,dp(16));box.addView(importLabel);
        TextView cancel=label("Annulla",15,accent,true);cancel.setPadding(dp(24),dp(16),dp(24),dp(16));cancel.setOnClickListener(v->{cancelled=true;finish();});box.addView(cancel);root.addView(box,new LinearLayout.LayoutParams(-1,0,1));
        if(uris.isEmpty()){finishImport(c,new ArrayList<>(),true);return;}
        new Thread(()->{
            ArrayList<ShareRules.Attachment> staged=new ArrayList<>();boolean ok=false;
            try{for(Uri u:uris){if(cancelled)throw new IOException();staged.add(importOne(u,staged.size()+1,uris.size()));}ok=!cancelled;}catch(Exception|OutOfMemoryError ignored){}
            boolean ready=ok;main.post(()->finishImport(c,staged,ready));
        },"veylo-share-import").start();
    }
    private ShareRules.Attachment importOne(Uri u,int index,int count)throws Exception{
        if(!readAllowed(u))throw new SecurityException();
        ContentResolver r=getContentResolver();String name="allegato",type=r.getType(u);long knownSize=-1;
        if(type==null||"application/octet-stream".equals(type))type=declaredMime;
        type=ShareRules.mime(type);
        try(Cursor cursor=r.query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){if(cursor!=null&&cursor.moveToFirst()){String value=cursor.getString(0);if(value!=null&&value.length()<=1024)name=FileWire.safeName(value);if(!cursor.isNull(1))knownSize=cursor.getLong(1);}}catch(Exception ignored){}
        String kind=ShareRules.kind(type);BlobStore.Meta meta;
        final String displayName=name;final long total="PHOTO".equals(kind)?-1:knownSize;
        final long[] last={0};BlobStore.ImportProgress update=bytes->{long now=SystemClock.elapsedRealtime();if(now-last[0]>=200||bytes==0){last[0]=now;main.post(()->{
            if(cancelled||!busy||isFinishing()||importLabel==null)return;
            boolean known=total>0&&total<=BlobStore.MAX;
            importBar.setIndeterminate(!known);if(known)importBar.setProgress((int)Math.min(1000,bytes*1000/total));
            importLabel.setText("Preparazione "+index+"/"+count+" · "+displayName+"\n"+String.format(Locale.ITALIAN,"%.1f MB",bytes/1048576d)+(known?String.format(Locale.ITALIAN," / %.1f MB",total/1048576d):"")+" · cifratura locale");
        });}};update.update(0);
        if("PHOTO".equals(kind)){
            byte[] jpg=MediaActions.jpeg(()->open(u),2048,FileWire.PHOTO_LIMIT);
            try(InputStream in=new ByteArrayInputStream(jpg)){meta=runtime.blobs.importStream(in,FileWire.PHOTO_LIMIT,update);}finally{Arrays.fill(jpg,(byte)0);}
            name="foto.jpg";type="image/jpeg";
        }else try(InputStream in=open(u)){meta=runtime.blobs.importStream(in,FileWire.limit(kind),update);}
        return new ShareRules.Attachment(kind,name,type,meta);
    }
    private InputStream open(Uri u)throws Exception{
        if(cancelled||!readAllowed(u))throw new IOException();InputStream in=getContentResolver().openInputStream(u);if(in==null)throw new IOException();
        return new FilterInputStream(in){
            private long consumed;
            private void check()throws IOException{if(cancelled||consumed>BlobStore.MAX)throw new IOException("Lettura annullata o troppo grande");}
            @Override public int read()throws IOException{check();int n=super.read();if(n>=0)consumed++;check();return n;}
            @Override public int read(byte[] b,int off,int len)throws IOException{check();int n=super.read(b,off,(int)Math.min(len,BlobStore.MAX+1L-consumed));if(n>0)consumed+=n;check();return n;}
            @Override public long skip(long n)throws IOException{check();long k=super.skip(Math.min(n,BlobStore.MAX+1L-consumed));consumed+=k;check();return k;}
        };
    }
    private void finishImport(ChatStore.Contact c,ArrayList<ShareRules.Attachment> staged,boolean ok){
        runtime.externalImports=Math.max(0,runtime.externalImports-1);
        if(ok&&!cancelled&&!isFinishing()&&!isDestroyed()&&eligible(c)&&runtime.queueShared(c,texts,staged)){
            committed=true;busy=false;
            if(runtime.consent)ChatService.ensure(this);
            try{startActivity(ChatNotifications.sharedChat(this,c.code));}catch(Exception ignored){}
            Toast.makeText(this,runtime.consent?"Condivisione in coda":"In coda · Tor sospeso",Toast.LENGTH_SHORT).show();finish();return;
        }
        for(ShareRules.Attachment a:staged)runtime.blobs.delete(a.meta.blob);
        busy=false;if(!cancelled&&!isFinishing()&&!isDestroyed()){render();VeyloDialogs.builder(this,secure).setTitle("Invio non riuscito").setMessage("Nessun nuovo messaggio è stato accodato. Verifica accesso ai file, dimensioni e spazio disponibile.").setPositiveButton("OK",null).show();}
    }
    private void fail(String msg,boolean setup){
        AlertDialog.Builder b=VeyloDialogs.builder(this,true).setTitle("Condividi con YapOn").setMessage(msg).setNegativeButton("Chiudi",(d,w)->finish()).setOnCancelListener(d->finish());
        if(setup)b.setPositiveButton("Apri YapOn",(d,w)->{startActivity(new Intent(this,MainActivity.class));finish();});
        else b.setPositiveButton("OK",(d,w)->finish());
        b.show();
    }
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(!busy&&runtime!=null&&runtime.profileConfirmed)render();}
    @Override public void onBackPressed(){cancelled=true;finish();}
    @Override public void onDestroy(){if(!committed)cancelled=true;avatarWorker.shutdownNow();super.onDestroy();}
}
