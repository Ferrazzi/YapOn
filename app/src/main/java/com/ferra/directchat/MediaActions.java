package com.ferra.directchat;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.location.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
/** Explicit pickers and foreground-only sensors. The inline gallery uses a separate optional photo grant. */
final class MediaActions {
    interface Host {void imported(String target,String purpose,String name,String mime,BlobStore.Meta meta);void card(String target,String text);void error(String message);default void importProgress(String target,long bytes,boolean finished){} default void recordingChanged(String target,boolean recording){}}
    final Activity a;final BlobStore blobs;final Host host;final ExecutorService io=Executors.newSingleThreadExecutor();
    final Handler timer=new Handler(Looper.getMainLooper());
    private static final java.util.concurrent.atomic.AtomicInteger PENDING_IMPORTS=new java.util.concurrent.atomic.AtomicInteger();
    static boolean importsPending(){return PENDING_IMPORTS.get()>0;}
    private static final ExecutorService IMPORTS=Executors.newSingleThreadExecutor();
    private static final Set<File> IMPORT_FILES=Collections.synchronizedSet(new HashSet<>());
    private final Context app;

    String target="",purpose="";File capture,recording,playing;MediaRecorder recorder;MediaPlayer player;AlertDialog recordDialog;LocationManager locations;LocationListener locationListener;AlertDialog locationDialog;
    private List<ExportItem> exporting=Collections.emptyList();volatile boolean foreground=true;
    static final int PICK=501,CAMERA=502,CONTACT=503,EXPORT=504,MIC=505,GPS=506,EXPORT_MANY=507,VIDEO_CAPTURE=508;
    private String recordTarget="",captureTarget="",capturePurpose="";private long recordStarted;private boolean micGrantedPending;private File limitRecording;private AlertDialog limitDialog;
    MediaActions(Activity a,BlobStore b,Host h,Bundle state){this.a=a;app=a.getApplicationContext();blobs=b;host=h;
        if(state!=null){ArrayList<Bundle> pending=state.getParcelableArrayList("pendingExports");if(pending!=null){ArrayList<ExportItem> items=new ArrayList<>();for(Bundle item:pending)try{items.add(new ExportItem(new BlobStore.Meta(item.getString("blob"),item.getLong("size"),item.getString("hash")),item.getString("name"),item.getString("mime")));}catch(Exception ignored){}exporting=items;}target=state.getString("mediaTarget","");purpose=state.getString("mediaPurpose","");String path=state.getString("cameraPending","");if(ComposerPolicy.safeCaptureName(path)){capture=new File(CaptureProvider.dir(a),path);captureTarget=state.getString("cameraTarget",target);capturePurpose=state.getString("cameraPurpose",purpose);}}
        File[] old=CaptureProvider.dir(a).listFiles();if(old!=null)for(File f:old)if(!IMPORT_FILES.contains(f)&&!f.equals(capture)&&(state==null||!f.getName().equals(state.getString("qrCapture",""))))f.delete();
        File[] tmp=a.getCacheDir().listFiles();if(tmp!=null)for(File f:tmp)if(!IMPORT_FILES.contains(f)&&(f.getName().startsWith("dc-record-")||f.getName().startsWith("dc-play-")))f.delete();
    }
    private AlertDialog.Builder builder(){return a instanceof MainActivity?((MainActivity)a).dialogBuilder():VeyloDialogs.builder(a,true);}
    void save(Bundle b){b.putString("mediaTarget",target);b.putString("mediaPurpose",purpose);if(capture!=null){b.putString("cameraPending",capture.getName());b.putString("cameraTarget",captureTarget);b.putString("cameraPurpose",capturePurpose);}if(!exporting.isEmpty()){ArrayList<Bundle> items=new ArrayList<>();for(ExportItem item:exporting){Bundle x=new Bundle();x.putString("blob",item.meta.blob);x.putString("hash",item.meta.hash);x.putLong("size",item.meta.size);x.putString("name",item.name);x.putString("mime",item.mime);items.add(x);}b.putParcelableArrayList("pendingExports",items);}}
    void pick(String target,String p,boolean camera){
        this.target=target;purpose=p;
        try{
            if(camera){if(capture!=null)return;captureTarget=target;capturePurpose=p;capture=new File(CaptureProvider.dir(a),UUID.randomUUID()+".jpg");if(!capture.createNewFile())throw new IOException();Uri u=Uri.parse("content://"+a.getPackageName()+".capture/"+capture.getName());
                Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);i.setClipData(ClipData.newRawUri("Foto",u));
                a.startActivityForResult(i,CAMERA);
            }else{String type=p.equals("AUDIO")?"audio/*":p.equals("FILE")?"*/*":"image/*";
                if("image/*".equals(type)&&Build.VERSION.SDK_INT>=33){
                    try{a.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType(type),PICK);return;}catch(ActivityNotFoundException ignored){}
                }
                a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type),PICK);}
        }catch(Exception e){if(capture!=null)capture.delete();capture=null;host.error("Impossibile aprire il selettore.");}
    }
    void captureVideo(String code){
        if(capture!=null||recorder!=null)return;captureTarget=code;capturePurpose="FILE";
        try{capture=new File(CaptureProvider.dir(a),UUID.randomUUID()+".mp4");if(!capture.createNewFile())throw new IOException();
            Uri uri=Uri.parse("content://"+a.getPackageName()+".capture/"+capture.getName());
            Intent i=new Intent(MediaStore.ACTION_VIDEO_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,uri)
                .putExtra(MediaStore.EXTRA_SIZE_LIMIT,(long)BlobStore.MAX)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("Video YapOn",uri));a.startActivityForResult(i,VIDEO_CAPTURE);
        }catch(Exception e){if(capture!=null){Uri uri=Uri.parse("content://"+a.getPackageName()+".capture/"+capture.getName());try{a.revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}capture.delete();capture=null;}host.error("Videocamera non disponibile.");}
    }
    void contact(String code){target=code;try{a.startActivityForResult(new Intent(Intent.ACTION_PICK,ContactsContract.CommonDataKinds.Phone.CONTENT_URI),CONTACT);}catch(Exception e){host.error("Rubrica non disponibile.");}}
    private String name(Uri u){try(Cursor c=a.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())return FileWire.safeName(c.getString(0));}catch(Exception ignored){}return "Allegato";}
    interface Source {InputStream open()throws Exception;}
    void importUri(String t,String p,String n,String mime,Uri uri){
        final ContentResolver resolver=app.getContentResolver();
        // Keep a picker URI usable after the activity closes when the provider permits it.
        boolean retained=false;try{resolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);retained=true;}catch(Exception ignored){}
        final boolean release=retained;
        importMedia(t,p,n,mime,()->resolver.openInputStream(uri),()->{if(release)try{resolver.releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}});
    }
    private void importFile(String t,String p,String n,String mime,File f){
        IMPORT_FILES.add(f);importMedia(t,p,n,mime,()->new FileInputStream(f),()->{f.delete();IMPORT_FILES.remove(f);});
    }
    void importMedia(String t,String p,String n,String mime,Source source,Runnable done){
        final BlobStore targetStore=blobs;final Host receiver=host;final Handler main=new Handler(Looper.getMainLooper());
        if(receiver instanceof ChatRuntime&&((ChatRuntime)receiver).backupBusy){receiver.error("Attendi la fine del backup.");if(done!=null)done.run();return;}
        PENDING_IMPORTS.incrementAndGet();
        IMPORTS.execute(()->{main.post(()->receiver.importProgress(t,0,false));
            final long[] lastReport={0};BlobStore.ImportProgress progress=bytes->{long now=android.os.SystemClock.elapsedRealtime();if(now-lastReport[0]>=250){lastReport[0]=now;main.post(()->receiver.importProgress(t,bytes,false));}};
            try{
            BlobStore.Meta meta;String kind=p;String filename=FileWire.safeName(n),type=FileWire.safeMime(mime);
            if(p.equals("PHOTO")||p.equals("OWN_AVATAR")){
                boolean avatar=!p.equals("PHOTO");byte[] data=jpeg(source,avatar?256:4096,avatar?FileWire.AVATAR_LIMIT:FileWire.PHOTO_LIMIT);
                try(InputStream in=new ByteArrayInputStream(data)){meta=targetStore.importStream(in,avatar?FileWire.AVATAR_LIMIT:FileWire.PHOTO_LIMIT,progress);}filename=avatar?"avatar.jpg":"foto.jpg";type="image/jpeg";
            }else try(InputStream in=source.open()){if(in==null)throw new IOException();meta=targetStore.importStream(in,LocationPacket.MIME.equals(type)?LocationPacket.MAX:FileWire.limit(kind),progress);}
            String finalName=filename,finalType=type;main.post(()->receiver.imported(t,p,finalName,finalType,meta));
        }catch(Exception|OutOfMemoryError e){main.post(()->receiver.error("Allegato non valido, troppo grande o spazio esaurito."));}finally{main.post(()->{PENDING_IMPORTS.decrementAndGet();receiver.importProgress(t,0,true);});if(done!=null)done.run();}});
    }
    static byte[] jpeg(Source source,int max,int limit)throws Exception{
        int orientation;try(InputStream in=source.open()){orientation=PhotoOrientation.read(in);}
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=source.open()){BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<=0||o.outHeight<=0||(long)o.outWidth*o.outHeight>80_000_000L)throw new IOException("Immagine non valida");
        int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>max*2)sample*=2;
        BitmapFactory.Options decode=new BitmapFactory.Options();decode.inSampleSize=sample;Bitmap b;try(InputStream in=source.open()){b=BitmapFactory.decodeStream(in,null,decode);}if(b==null)throw new IOException();
        Bitmap oriented=PhotoOrientation.apply(b,orientation);if(oriented!=b)b.recycle();b=oriented;
        try{float scale=Math.min(1f,(float)max/Math.max(b.getWidth(),b.getHeight()));Bitmap sized=scale<1?Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*scale)),Math.max(1,Math.round(b.getHeight()*scale)),true):b;
            try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(!sized.compress(Bitmap.CompressFormat.JPEG,82,out)||out.size()>limit)throw new IOException();return out.toByteArray();}finally{if(sized!=b)sized.recycle();}
        }finally{b.recycle();}
    }
    void result(int request,int result,Intent data){
        if(request==CAMERA||request==VIDEO_CAPTURE){
            File f=capture;capture=null;if(f==null)return;String t=captureTarget,p=capturePurpose;captureTarget=capturePurpose="";Uri u=Uri.parse("content://"+a.getPackageName()+".capture/"+f.getName());
            try{a.revokeUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}
            boolean video=request==VIDEO_CAPTURE;
            if(result!=Activity.RESULT_OK||ComposerPolicy.videoCaptureName(f.getName())!=video){f.delete();return;}
            if(!video){importFile(t,p,"foto.jpg","image/jpeg",f);return;}
            if(f.length()>0&&f.length()<=BlobStore.MAX){importFile(t,"FILE","video.mp4","video/mp4",f);return;}
            boolean oversized=f.length()>BlobStore.MAX;f.delete();
            if(!oversized&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme())){Uri returned=data.getData();try{String mime=a.getContentResolver().getType(returned);if(FileWire.safeMime(mime).startsWith("video/")){importUri(t,"FILE",name(returned),mime,returned);return;}}catch(Exception ignored){}}
            host.error(oversized?"Video troppo grande per l'invio.":"Nessun video disponibile.");return;
        }
        if(request==EXPORT||request==EXPORT_MANY){
            List<ExportItem> items=exporting;exporting=Collections.emptyList();
            if(result!=Activity.RESULT_OK||data==null||data.getData()==null||!"content".equals(data.getData().getScheme())||items.isEmpty())return;
            Uri destination=data.getData();
            io.execute(()->{
                int saved=0;ContentResolver resolver=app.getContentResolver();
                for(ExportItem item:items){Uri doc=null;try{
                    if(request==EXPORT_MANY){Uri folder=DocumentsContract.buildDocumentUriUsingTree(destination,DocumentsContract.getTreeDocumentId(destination));doc=DocumentsContract.createDocument(resolver,folder,item.mime,item.name);}
                    else doc=destination;
                    if(doc==null)throw new IOException();
                    try(OutputStream out=resolver.openOutputStream(doc,"w")){if(out==null)throw new IOException();blobs.export(item.meta,out);}
                    saved++;
                }catch(Exception e){if(doc!=null&&request==EXPORT_MANY)try{DocumentsContract.deleteDocument(resolver,doc);}catch(Exception ignored){}}
                }
                final int count=saved,total=items.size();a.runOnUiThread(()->host.error(count==total?(total==1?"File salvato.":total+" file salvati."):"Salvati "+count+" di "+total+" · controlla eventuali copie incomplete."));
            });return;
        }
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null||!"content".equals(data.getData().getScheme()))return;Uri u=data.getData();
        if(request==PICK){String n=name(u),mime=a.getContentResolver().getType(u);String kind="FILE".equals(purpose)&&FileWire.safeMime(mime).startsWith("audio/")?"AUDIO":purpose;importUri(target,kind,n,mime,u);}
        if(request==CONTACT)try(Cursor c=a.getContentResolver().query(u,new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER},null,null,null)){
            if(c==null||!c.moveToFirst())throw new IOException();String t=target,n=c.getString(0),p=c.getString(1),wire=CardCodec.contact(n,p);builder().setTitle("Condividi contatto?").setMessage(n+"\n"+p).setPositiveButton("Invia",(d,w)->host.card(t,wire)).setNegativeButton("Annulla",null).show();
        }catch(Exception e){host.error("Contatto non leggibile.");}
    }
    static final class ExportItem{
        final BlobStore.Meta meta;final String name,mime;
        ExportItem(BlobStore.Meta m,String n,String type){meta=m;name=FileWire.safeName(n);mime=AttachmentMime.resolve(name,type);}
    }
    void open(BlobStore.Meta m,String name,String mime){
        Uri uri=null;
        try{
            uri=OpenAttachmentProvider.issue(a,blobs,m,name,mime);
            Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,AttachmentMime.resolve(name,mime)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.setClipData(ClipData.newRawUri("Allegato YapOn",uri));Intent chooser=Intent.createChooser(view,"Apri con…");
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);chooser.setClipData(view.getClipData());a.startActivity(chooser);
        }catch(Exception e){if(uri!=null)OpenAttachmentProvider.revoke(uri);host.error("Nessuna app compatibile. Puoi salvare l’allegato dal menu di selezione.");}
    }
    void export(BlobStore.Meta m,String name,String mime){exportFiles(Collections.singletonList(new ExportItem(m,name,mime)));}
    void exportFiles(List<ExportItem> items){
        if(items.isEmpty()||!exporting.isEmpty())return;exporting=new ArrayList<>(items);
        try{
            if(items.size()==1){ExportItem item=items.get(0);a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(item.mime).putExtra(Intent.EXTRA_TITLE,item.name),EXPORT);}
            else a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION),EXPORT_MANY);
        }catch(Exception e){exporting=Collections.emptyList();host.error("Selettore di file non disponibile.");}
    }
    boolean isRecording(){return recorder!=null;}
    String recordingTarget(){return recordTarget;}
    long recordingSince(){return recordStarted;}
    void record(String code){
        if(recorder!=null||!foreground||limitRecording!=null)return;recordTarget=code;micGrantedPending=false;
        if(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);return;}startRecording();
    }
    private void startRecording(){try{
        if(recorder!=null||recordTarget.isEmpty()||!foreground||a instanceof MainActivity&&!((MainActivity)a).canRecord(recordTarget))return;recording=File.createTempFile("dc-record-",".m4a",a.getCacheDir());recorder=new MediaRecorder();recorder.setAudioSource(MediaRecorder.AudioSource.MIC);recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);recorder.setAudioEncodingBitRate(96000);recorder.setMaxDuration(900000);recorder.setMaxFileSize(FileWire.AUDIO_LIMIT);recorder.setOutputFile(recording.getAbsolutePath());recorder.setOnInfoListener((r,w,e)->{if(r==recorder&&(w==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED||w==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED))endRecording(false,true);});recorder.prepare();recorder.start();recordStarted=SystemClock.elapsedRealtime();host.recordingChanged(recordTarget,true);
        if(a instanceof MainActivity){((MainActivity)a).recordingUiChanged(recordTarget,true,recordStarted);return;}
        recordDialog=builder().setTitle("Messaggio vocale").setMessage("Registrazione in corso… massimo 15 minuti").setPositiveButton("Invia",(d,w)->finishRecord(true)).setNegativeButton("Annulla",(d,w)->finishRecord(false)).setOnCancelListener(d->finishRecord(false)).show();
    }catch(Exception e){if(recorder!=null)finishRecord(false);else{if(recording!=null)recording.delete();recording=null;recordTarget="";}host.error("Registrazione non disponibile.");}}
    void finishRecord(boolean send){endRecording(send,false);}
    private void endRecording(boolean send,boolean limit){MediaRecorder r=recorder;recorder=null;if(r==null)return;String destination=recordTarget;recordTarget="";recordStarted=0;host.recordingChanged(destination,false);
        File f=recording;recording=null;try{r.stop();}catch(Exception e){send=false;limit=false;}finally{try{r.release();}catch(Exception ignored){}}
        if(a instanceof MainActivity)((MainActivity)a).recordingUiChanged(destination,false,0);
        if(recordDialog!=null){recordDialog.dismiss();recordDialog=null;}if(f==null)return;
        if(send&&f.length()>0){importFile(destination,"AUDIO","messaggio-vocale.m4a","audio/mp4",f);return;}
        if(limit&&f.length()>0&&foreground&&a instanceof MainActivity&&((MainActivity)a).canRecord(destination)){
            limitRecording=f;limitDialog=builder().setTitle("Limite registrazione raggiunto").setMessage("Inviare il vocale registrato?")
                .setPositiveButton("Invia",(d,w)->{if(limitRecording==f&&((MainActivity)a).canRecord(destination)){limitRecording=null;importFile(destination,"AUDIO","messaggio-vocale.m4a","audio/mp4",f);}})
                .setNegativeButton("Annulla",null).setOnDismissListener(d->{if(limitRecording==f){limitRecording=null;f.delete();}limitDialog=null;}).show();return;
        }
        f.delete();
    }
    void position(String code){target=code;if(a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED&&a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},GPS);return;}getLocation();}
    private void getLocation(){stopLocation();final String t=target;try{
        locations=(LocationManager)a.getSystemService(Context.LOCATION_SERVICE);boolean fine=a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        String provider=LocationManager.GPS_PROVIDER;
        if(!fine){host.error("Per la posizione offline consenti la posizione precisa GPS.");return;}
        if(!locations.isProviderEnabled(provider))throw new IOException();
        locationDialog=builder().setTitle("Posizione corrente").setMessage("Ricerca della posizione…").setNegativeButton("Annulla",(d,w)->stopLocation()).setOnCancelListener(d->stopLocation()).show();
        locationListener=new LocationListener(){public void onLocationChanged(Location l){if(locationListener!=this)return;stopLocation();prepareOfflinePosition(t,l.getLatitude(),l.getLongitude(),l.getAccuracy());}public void onProviderEnabled(String p){}public void onProviderDisabled(String p){}public void onStatusChanged(String p,int s,Bundle b){}};
        locations.requestLocationUpdates(provider,0,0,locationListener,Looper.getMainLooper());LocationListener current=locationListener;timer.postDelayed(()->{if(locationListener==current){stopLocation();host.error("Posizione non trovata. Riprova all'aperto.");}},25000);
    }catch(Exception e){stopLocation();host.error("Attiva la posizione nelle impostazioni.");}}
    private void prepareOfflinePosition(String t,double lat,double lon,float accuracy){
        AlertDialog loading=builder().setTitle("Posizione corrente").setMessage("Preparazione mappa…").setNegativeButton("Annulla",null).create();
        loading.show();
        OfflineMaps.WORKER.execute(()->{try{
            LocationPacket preview=OfflineMaps.position(app,lat,lon);
            String address=preview.address;byte[] image=preview.image;String credit=preview.credit;
            if(image.length==0){image=OsmHelper.fetchMapImage(lat,lon);credit=image.length>0?OsmHelper.CREDIT:credit;}
            if(address.isEmpty()){String osm=OsmHelper.reverseGeocode(lat,lon);if(!osm.isEmpty())address=osm;}
            final byte[] finalImage=image;final String finalAddress=address;final String finalCredit=credit;
            Bitmap map=finalImage.length>0?BitmapFactory.decodeByteArray(finalImage,0,finalImage.length):null;
            timer.post(()->{if(!foreground||!loading.isShowing()||a.isFinishing()||a.isDestroyed()){if(map!=null)map.recycle();loading.dismiss();return;}loading.dismiss();
                LinearLayout form=new LinearLayout(a);form.setOrientation(LinearLayout.VERTICAL);int pad=(int)(18*a.getResources().getDisplayMetrics().density);form.setPadding(pad,0,pad,0);
                if(map!=null){ImageView iv=new ImageView(a);iv.setAdjustViewBounds(true);iv.setImageBitmap(map);form.addView(iv,new LinearLayout.LayoutParams(-1,-2));TextView cred=new TextView(a);cred.setText(finalCredit);cred.setTextSize(11);form.addView(cred);}
                TextView detail=new TextView(a);detail.setText(preview.coordinates()+"\nPrecisione stimata: "+Math.round(accuracy)+" m"+(map==null?"\nMappa non disponibile per questa zona.":""));form.addView(detail);
                EditText street=new EditText(a);street.setHint("Località o indirizzo (facoltativo)");street.setText(finalAddress);street.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(240)});street.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);form.addView(street);TextView note=new TextView(a);note.setText(finalAddress.isEmpty()?"Inserisci la via se la conosci.":"Indirizzo trovato automaticamente. Modifica se necessario.");form.addView(note);
                builder().setTitle("Inviare la posizione?").setView(form).setPositiveButton("Invia",(d,w)->{try{
                    LocationPacket packet=new LocationPacket(lat,lon,street.getText().toString(),finalCredit.isEmpty()&&finalImage.length>0?OsmHelper.CREDIT:finalCredit,finalImage);byte[] encoded=packet.encode();importMedia(t,"FILE","posizione.veylo",LocationPacket.MIME,()->new ByteArrayInputStream(encoded),null);
                }catch(Exception e){host.error("Posizione non valida.");}}).setNegativeButton("Annulla",null).show();
            });
        }catch(Exception|OutOfMemoryError e){timer.post(()->{loading.dismiss();host.error("Posizione non disponibile.");});}});
    }
    void stopLocation(){if(locations!=null&&locationListener!=null)try{locations.removeUpdates(locationListener);}catch(Exception ignored){}locationListener=null;if(locationDialog!=null){locationDialog.dismiss();locationDialog=null;}}
    void resumePendingMic(){if(micGrantedPending&&a instanceof MainActivity&&!((MainActivity)a).canRecord(recordTarget)){micGrantedPending=false;recordTarget="";}else startPendingMic();}
    void startPendingMic(){if(!micGrantedPending)return;if(a instanceof MainActivity&&!((MainActivity)a).canRecord(recordTarget))return;micGrantedPending=false;startRecording();}
    void permission(int code){if(code==MIC){if(a.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){micGrantedPending=true;if(a instanceof MainActivity&&((MainActivity)a).composerResumed())resumePendingMic();else startPendingMic();}else{recordTarget="";micGrantedPending=false;host.error("Permesso microfono negato.");}}if(code==GPS){if(a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED||a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)getLocation();else host.error("Permesso posizione negato.");}}
    private long playbackTicket;
    private boolean playbackPending,playbackPrepared,playbackPaused;private float playbackSpeed=1f;private BlobMediaSource playbackSource;
    boolean playbackActive(){return playbackPending||player!=null;}
    boolean playbackReady(){return playbackPrepared&&player!=null;}
    boolean playbackPlaying(){return playbackReady()&&!playbackPaused;}
    float playbackSpeed(){return playbackSpeed;}
    int playbackDuration(){try{return playbackReady()?Math.max(0,player.getDuration()):0;}catch(Exception e){return 0;}}
    int playbackPosition(){try{return playbackReady()?Math.max(0,player.getCurrentPosition()):0;}catch(Exception e){return 0;}}
    void seekFraction(int position){if(!playbackReady())return;try{player.seekTo((long)playbackDuration()*Math.max(0,Math.min(1000,position))/1000,MediaPlayer.SEEK_CLOSEST);}catch(Exception ignored){}}
    void speed(float speed){
        playbackSpeed=speed==2f?2f:speed==1.5f?1.5f:1f;
        if(playbackPlaying())try{player.setPlaybackParams(player.getPlaybackParams().setSpeed(playbackSpeed).setPitch(1f));}catch(Exception e){try{float actual=player.getPlaybackParams().getSpeed();playbackSpeed=actual==2f?2f:actual==1.5f?1.5f:1f;}catch(Exception ignored){playbackSpeed=1f;}host.error("Velocità non supportata dal decoder.");}
    }
    void togglePause(){
        if(!playbackReady())return;
        try{if(playbackPaused){player.start();playbackPaused=false;speed(playbackSpeed);}else{player.pause();playbackPaused=true;}}catch(Exception e){stopPlayer();host.error("Riproduzione non disponibile.");}
    }
    void play(BlobStore.Meta meta){
        stopPlayer();final long ticket=playbackTicket;playbackPending=true;
        try{
            playbackSource=new BlobMediaSource(blobs,meta);player=new MediaPlayer();MediaPlayer current=player;current.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            current.setDataSource(playbackSource);playbackPending=false;
            current.setOnCompletionListener(mp->{if(player==mp)stopPlayer();});
            current.setOnErrorListener((mp,what,extra)->{if(player==mp){stopPlayer();host.error("Audio non riproducibile.");}return true;});
            current.setOnPreparedListener(mp->{if(player==mp&&ticket==playbackTicket&&foreground){try{playbackPrepared=true;playbackPaused=false;mp.start();speed(playbackSpeed);}catch(Exception e){stopPlayer();host.error("Audio non riproducibile.");}}});current.prepareAsync();
        }catch(Exception e){stopPlayer();host.error("Audio non disponibile.");}
    }
    void stopPlayer(){playbackTicket++;playbackPending=false;playbackPrepared=false;playbackPaused=false;if(player!=null){player.release();player=null;}if(playbackSource!=null){playbackSource.close();playbackSource=null;}if(playing!=null){playing.delete();playing=null;}}
    void resume(){foreground=true;}
    void stop(){foreground=false;finishRecord(false);if(limitDialog!=null){limitDialog.dismiss();limitDialog=null;}if(limitRecording!=null){limitRecording.delete();limitRecording=null;}stopLocation();stopPlayer();}
    void destroy(){stop();io.shutdown();}
}
