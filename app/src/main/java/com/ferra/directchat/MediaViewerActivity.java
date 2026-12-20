package com.ferra.directchat;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

public class MediaViewerActivity extends Activity {
    private ChatRuntime runtime;
    private BlobStore blobs;
    private String contactCode,messageId,senderName,mime;
    private long timestamp,blobSize;
    private String blobId,blobHash;
    private boolean isVideo,controlsVisible=true;
    private FrameLayout rootFrame;
    private LinearLayout topBar,bottomBar;
    private VideoView videoView;
    private ImageView photoView;
    private SeekBar seekBar;
    private TextView timeLabel,durationLabel,speedLabel;
    private Handler handler=new Handler(Looper.getMainLooper());
    private Uri videoUri;
    private boolean night;
    private Runnable videoTick;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        try{runtime=ChatRuntime.get(this);}catch(Exception e){finish();return;}blobs=runtime.blobs;
        night=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        Intent i=getIntent();
        contactCode=i.getStringExtra("contactCode");messageId=i.getStringExtra("messageId");
        senderName=i.getStringExtra("senderName");mime=i.getStringExtra("mime");
        timestamp=i.getLongExtra("timestamp",0);blobSize=i.getLongExtra("blobSize",0);
        blobId=i.getStringExtra("blobId");blobHash=i.getStringExtra("blobHash");
        isVideo=mime!=null&&mime.startsWith("video/");
        getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        buildUI();
        if(isVideo)loadVideo();else loadPhoto();
    }

    private int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
    private int accent(){return night?0xFF48D2C7:0xFF007D81;}

    private void buildUI(){
        rootFrame=new FrameLayout(this);rootFrame.setBackgroundColor(Color.BLACK);
        rootFrame.setOnClickListener(v->toggleControls());

        if(isVideo){
            videoView=new VideoView(this);
            rootFrame.addView(videoView,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        }else{
            photoView=new ImageView(this);photoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            rootFrame.addView(photoView,new FrameLayout.LayoutParams(-1,-1));
        }

        topBar=new LinearLayout(this);topBar.setOrientation(LinearLayout.HORIZONTAL);topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(0xCC000000);topBar.setPadding(dp(8),dp(6),dp(8),dp(6));
        Glyph back=new Glyph(this,"back",Color.WHITE);back.setOnClickListener(v->finish());
        topBar.addView(back,new LinearLayout.LayoutParams(dp(32),dp(32)));
        View spacer1=new View(this);topBar.addView(spacer1,new LinearLayout.LayoutParams(dp(12),1));
        LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);
        TextView nameV=new TextView(this);nameV.setText(senderName!=null?senderName:"");nameV.setTextColor(Color.WHITE);nameV.setTextSize(16);nameV.setTypeface(Typeface.DEFAULT_BOLD);nameV.setMaxLines(1);nameV.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(nameV,new LinearLayout.LayoutParams(-2,-2));
        if(timestamp>0){
            TextView dateV=new TextView(this);
            java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd/MM/yy HH:mm",java.util.Locale.ITALIAN);
            dateV.setText(fmt.format(new java.util.Date(timestamp)));dateV.setTextColor(0xBBFFFFFF);dateV.setTextSize(12);
            info.addView(dateV,new LinearLayout.LayoutParams(-2,-2));
        }
        info.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));topBar.addView(info);

        Glyph download=new Glyph(this,"download",Color.WHITE);download.setOnClickListener(v->exportMedia());
        topBar.addView(download,new LinearLayout.LayoutParams(dp(36),dp(36)));
        View spacer2=new View(this);topBar.addView(spacer2,new LinearLayout.LayoutParams(dp(8),1));
        Glyph forward=new Glyph(this,"send",Color.WHITE);forward.setOnClickListener(v->forwardMedia());
        topBar.addView(forward,new LinearLayout.LayoutParams(dp(36),dp(36)));

        rootFrame.addView(topBar,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));

        bottomBar=new LinearLayout(this);bottomBar.setOrientation(LinearLayout.VERTICAL);bottomBar.setBackgroundColor(0xCC000000);

        if(isVideo){
            LinearLayout videoControls=new LinearLayout(this);videoControls.setOrientation(LinearLayout.HORIZONTAL);
            videoControls.setGravity(Gravity.CENTER_VERTICAL);videoControls.setPadding(dp(12),dp(6),dp(12),dp(2));
            timeLabel=new TextView(this);timeLabel.setText("00:00");timeLabel.setTextColor(Color.WHITE);timeLabel.setTextSize(12);
            videoControls.addView(timeLabel,new LinearLayout.LayoutParams(-2,-2));
            View s1=new View(this);videoControls.addView(s1,new LinearLayout.LayoutParams(dp(8),1));
            seekBar=new SeekBar(this);seekBar.setMax(1000);seekBar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
            seekBar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent()));
            seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar b){}
                public void onProgressChanged(SeekBar b,int p,boolean user){if(user&&videoView!=null&&videoView.getDuration()>0){int pos=(int)((long)videoView.getDuration()*p/1000);videoView.seekTo(pos);timeLabel.setText(formatTime(pos/1000));}}
                public void onStopTrackingTouch(SeekBar b){}
            });
            videoControls.addView(seekBar,new LinearLayout.LayoutParams(0,-2,1));
            View s2=new View(this);videoControls.addView(s2,new LinearLayout.LayoutParams(dp(8),1));
            durationLabel=new TextView(this);durationLabel.setText("00:00");durationLabel.setTextColor(Color.WHITE);durationLabel.setTextSize(12);
            videoControls.addView(durationLabel,new LinearLayout.LayoutParams(-2,-2));
            View s3=new View(this);videoControls.addView(s3,new LinearLayout.LayoutParams(dp(12),1));
            speedLabel=new TextView(this);speedLabel.setText("1,0x");speedLabel.setTextColor(accent());speedLabel.setTextSize(12);speedLabel.setTypeface(Typeface.DEFAULT_BOLD);
            speedLabel.setOnClickListener(v->{
                if(videoView==null)return;
                String cur=speedLabel.getText().toString();
                float next=cur.equals("1,0x")?1.5f:cur.equals("1,5x")?2f:1f;
                speedLabel.setText(next==1f?"1,0x":next==1.5f?"1,5x":"2,0x");
            });
            videoControls.addView(speedLabel,new LinearLayout.LayoutParams(-2,-2));
            bottomBar.addView(videoControls,new LinearLayout.LayoutParams(-1,-2));
        }

        LinearLayout replyRow=new LinearLayout(this);replyRow.setOrientation(LinearLayout.HORIZONTAL);
        replyRow.setGravity(Gravity.CENTER_VERTICAL);replyRow.setPadding(dp(12),dp(6),dp(12),dp(10));
        EditText replyField=new EditText(this);replyField.setHint("Rispondi");replyField.setHintTextColor(0x88FFFFFF);
        replyField.setTextColor(Color.WHITE);replyField.setTextSize(14);replyField.setBackgroundColor(Color.TRANSPARENT);
        replyField.setSingleLine(true);replyField.setImeOptions(EditorInfo.IME_ACTION_SEND);
        replyField.setOnEditorActionListener((v,a,e)->{
            if(a==EditorInfo.IME_ACTION_SEND){sendReply(v.getText().toString().trim());v.setText("");return true;}
            return false;
        });
        replyRow.addView(replyField,new LinearLayout.LayoutParams(0,-2,1));

        int[] quickIdx={2,3,4};
        for(int idx:quickIdx){
            TextView em=new TextView(this);em.setText(ReactionWire.EMOJI[idx]);em.setTextSize(24);em.setPadding(dp(6),0,dp(6),0);
            final int ri=idx;em.setOnClickListener(v->sendReaction(ri));
            replyRow.addView(em,new LinearLayout.LayoutParams(-2,-2));
        }
        Glyph sendBtn=new Glyph(this,"send",Color.WHITE);
        sendBtn.setOnClickListener(v->{String t=replyField.getText().toString().trim();if(!t.isEmpty()){sendReply(t);replyField.setText("");}});
        replyRow.addView(sendBtn,new LinearLayout.LayoutParams(dp(32),dp(32)));

        bottomBar.addView(replyRow,new LinearLayout.LayoutParams(-1,-2));
        rootFrame.addView(bottomBar,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));

        setContentView(rootFrame);
    }

    private void loadPhoto(){
        new Thread(()->{
            try{
                BlobStore.Meta m=new BlobStore.Meta(blobId,blobSize,blobHash);
                byte[] data=blobs.small(m,FileWire.PHOTO_LIMIT);
                Bitmap bmp=BitmapFactory.decodeByteArray(data,0,data.length);
                java.util.Arrays.fill(data,(byte)0);
                if(bmp!=null)runOnUiThread(()->{if(!isFinishing())photoView.setImageBitmap(bmp);});
            }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{Toast.makeText(this,"Foto non disponibile.",Toast.LENGTH_SHORT).show();finish();});}
        }).start();
    }

    private void loadVideo(){
        try{
            BlobStore.Meta m=new BlobStore.Meta(blobId,blobSize,blobHash);
            videoUri=OpenAttachmentProvider.issue(this,blobs,m,"video",mime);
            videoView.setVideoURI(videoUri);
            videoView.setOnPreparedListener(mp->{
                durationLabel.setText(formatTime(mp.getDuration()/1000));
                mp.setLooping(false);
                startVideoTick();
            });
            videoView.setOnCompletionListener(mp->{stopVideoTick();timeLabel.setText(formatTime(videoView.getDuration()/1000));seekBar.setProgress(1000);});
            videoView.setOnErrorListener((mp,w,e)->{Toast.makeText(this,"Video non riproducibile.",Toast.LENGTH_SHORT).show();finish();return true;});
            videoView.start();
        }catch(Exception e){Toast.makeText(this,"Video non disponibile.",Toast.LENGTH_SHORT).show();finish();}
    }

    private void startVideoTick(){
        videoTick=new Runnable(){public void run(){
            if(videoView!=null&&videoView.isPlaying()){
                int pos=videoView.getCurrentPosition()/1000;int dur=videoView.getDuration()/1000;
                timeLabel.setText(formatTime(pos));if(dur>0)seekBar.setProgress((int)((long)videoView.getCurrentPosition()*1000/videoView.getDuration()));
            }
            handler.postDelayed(this,500);
        }};handler.post(videoTick);
    }

    private void stopVideoTick(){if(videoTick!=null){handler.removeCallbacks(videoTick);videoTick=null;}}

    private void toggleControls(){
        controlsVisible=!controlsVisible;
        topBar.setVisibility(controlsVisible?View.VISIBLE:View.GONE);
        bottomBar.setVisibility(controlsVisible?View.VISIBLE:View.GONE);
        if(isVideo&&videoView!=null){if(videoView.isPlaying())videoView.pause();else videoView.start();}
    }

    private String formatTime(int secs){return String.format(java.util.Locale.ITALIAN,"%02d:%02d",secs/60,secs%60);}

    private void sendReply(String text){
        if(text.isEmpty()||contactCode==null)return;
        ChatStore.Contact c=runtime.store.find(contactCode);
        if(c==null)return;
        runtime.queueText(c,text);
        Toast.makeText(this,"Risposta inviata",Toast.LENGTH_SHORT).show();
    }

    private void sendReaction(int emojiIdx){
        if(messageId==null||contactCode==null)return;
        ChatStore.Contact c=runtime.store.find(contactCode);
        if(c==null)return;
        for(ChatStore.Message m:c.messages)if(m.id.equals(messageId)){runtime.react(c,m,emojiIdx);Toast.makeText(this,ReactionWire.EMOJI[emojiIdx],Toast.LENGTH_SHORT).show();return;}
    }

    private void exportMedia(){
        try{
            BlobStore.Meta m=new BlobStore.Meta(blobId,blobSize,blobHash);
            String name=isVideo?"video.mp4":"foto.jpg";
            Uri uri=OpenAttachmentProvider.issue(this,blobs,m,name,mime);
            Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.setClipData(ClipData.newRawUri("Allegato YapOn",uri));
            startActivity(Intent.createChooser(view,"Salva con…"));
        }catch(Exception e){Toast.makeText(this,"Non disponibile.",Toast.LENGTH_SHORT).show();}
    }

    private void forwardMedia(){
        Toast.makeText(this,"Funzione in arrivo",Toast.LENGTH_SHORT).show();
    }

    @Override protected void onPause(){
        super.onPause();
        if(isVideo&&videoView!=null)videoView.pause();stopVideoTick();
    }

    @Override protected void onDestroy(){
        super.onDestroy();stopVideoTick();
        if(videoUri!=null)OpenAttachmentProvider.revoke(videoUri);
    }

    static void show(Activity a,ChatStore.Contact c,ChatStore.Message m,String senderName){
        Intent i=new Intent(a,MediaViewerActivity.class);
        i.putExtra("contactCode",c.code);i.putExtra("messageId",m.id);
        i.putExtra("senderName",senderName);i.putExtra("mime",m.mime);
        i.putExtra("timestamp",m.time);i.putExtra("blobId",m.blob);
        i.putExtra("blobSize",m.size);i.putExtra("blobHash",m.hash);
        a.startActivity(i);
    }
}
