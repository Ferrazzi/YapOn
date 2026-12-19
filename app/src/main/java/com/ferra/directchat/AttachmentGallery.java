package com.ferra.directchat;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.CancellationSignal;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Original Veylo bottom panel. The gallery is read only after Android grants access;
 * selection stays in memory and imports happen only on an explicit Send action. */
final class AttachmentGallery extends Dialog {
    interface Actions {
        void requestGallery();
        void browse();
        void camera();
        void file();
        void position();
        void contact();
        void sendPhotos(List<Uri> uris);
    }

    private final Activity host;
    private final Actions actions;
    private final int surface,ink,muted,edge,accent,primary,soft;
    private final GridView grid;
    private final LinearLayout placeholder,selectionBar;
    private final ScrollView placeholderScroll;
    private final TextView accessAction,description,sendButton,count,permissionAction;
    private final GalleryAdapter adapter;
    private final List<Uri> items=new ArrayList<>();
    private final GallerySelection<Uri> selected=new GallerySelection<>(GalleryAccess.MAX_SELECTION);
    private final ExecutorService queryWorker=Executors.newSingleThreadExecutor();
    private final ThreadPoolExecutor thumbWorker=new ThreadPoolExecutor(2,2,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(64),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final LruCache<Uri,Bitmap> cache=new LruCache<Uri,Bitmap>(8*1024*1024){@Override protected int sizeOf(Uri key,Bitmap value){return Math.max(1,value.getAllocationByteCount());}};
    private CancellationSignal queryCancellation;
    private volatile int generation;
    private volatile boolean foreground,closed;
    private final int columns;

    AttachmentGallery(Activity host,Actions actions,boolean dark,boolean secure,int surface,int ink,int muted,int edge,int accent,int primary,int soft){
        super(host);
        this.host=host;this.actions=actions;this.surface=surface;this.ink=ink;this.muted=muted;this.edge=edge;this.accent=accent;this.primary=primary;this.soft=soft;
        columns=host.getResources().getConfiguration().screenWidthDp>=600?5:3;
        LinearLayout panel=new LinearLayout(host);panel.setOrientation(LinearLayout.VERTICAL);panel.setBackground(corners(surface));panel.setPadding(dp(12),dp(10),dp(12),dp(10));
        View grip=new View(host);grip.setBackground(shape(muted,4));grip.setAlpha(.38f);LinearLayout.LayoutParams gripLp=new LinearLayout.LayoutParams(dp(34),dp(4));gripLp.gravity=Gravity.CENTER_HORIZONTAL;panel.addView(grip,gripLp);
        LinearLayout top=row();top.setPadding(dp(2),dp(4),dp(2),dp(4));
        LinearLayout titles=new LinearLayout(host);titles.setOrientation(LinearLayout.VERTICAL);TextView title=text("Foto recenti",19,ink,true);titles.addView(title);
        description=text("Allegati",11,muted,false);titles.addView(description);top.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        accessAction=text("Altre foto",13,accent,true);accessAction.setGravity(Gravity.CENTER);accessAction.setPadding(dp(9),0,dp(9),0);accessAction.setOnClickListener(v->finish(actions::browse));top.addView(accessAction,new LinearLayout.LayoutParams(-2,dp(44)));
        panel.addView(top,new LinearLayout.LayoutParams(-1,-2));

        permissionAction=text("Gestisci foto selezionate",12,accent,true);permissionAction.setGravity(Gravity.CENTER_VERTICAL);permissionAction.setPadding(dp(4),0,dp(4),0);permissionAction.setMinHeight(dp(36));permissionAction.setVisibility(View.GONE);permissionAction.setOnClickListener(v->actions.requestGallery());panel.addView(permissionAction,new LinearLayout.LayoutParams(-1,-2));

        FrameLayout center=new FrameLayout(host);grid=new GridView(host);grid.setNumColumns(columns);grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setVerticalSpacing(dp(3));grid.setHorizontalSpacing(dp(3));grid.setVerticalScrollBarEnabled(false);grid.setClipToPadding(false);grid.setSelector(new ColorDrawable(Color.TRANSPARENT));adapter=new GalleryAdapter();grid.setAdapter(adapter);
        center.addView(grid,new FrameLayout.LayoutParams(-1,-1));
        grid.setOnScrollListener(new AbsListView.OnScrollListener(){
            @Override public void onScrollStateChanged(AbsListView v,int state){if(state==SCROLL_STATE_IDLE&&foreground&&!closed){adapter.notifyDataSetChanged();}}
            @Override public void onScroll(AbsListView v,int first,int visible,int total){}
        });
        grid.setOnItemClickListener((parent,view,position,id)->{
            if(!foreground||GalleryAccess.access(host)==GalleryAccess.NONE||position<0||position>=items.size())return;
            Uri uri=items.get(position);if(!selected.toggle(uri)){Toast.makeText(host,"Puoi selezionare fino a "+GalleryAccess.MAX_SELECTION+" foto.",Toast.LENGTH_SHORT).show();return;}
            adapter.notifyDataSetChanged();updateSelection();
        });
        placeholder=new LinearLayout(host);placeholder.setPadding(dp(14),dp(4),dp(14),dp(4));placeholder.setGravity(Gravity.CENTER);placeholder.setOrientation(LinearLayout.VERTICAL);placeholderScroll=new ScrollView(host);placeholderScroll.setFillViewport(true);placeholderScroll.addView(placeholder,new ScrollView.LayoutParams(-1,-2));center.addView(placeholderScroll,new FrameLayout.LayoutParams(-1,-1));panel.addView(center,new LinearLayout.LayoutParams(-1,0,1));

        selectionBar=row();selectionBar.setPadding(dp(4),dp(6),dp(2),dp(6));
        count=text("",13,ink,true);selectionBar.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        sendButton=text("Invia",14,Color.WHITE,true);sendButton.setGravity(Gravity.CENTER);sendButton.setPadding(dp(20),0,dp(20),0);sendButton.setBackground(shape(primary,20));selectionBar.addView(sendButton,new LinearLayout.LayoutParams(-2,dp(42)));
        sendButton.setOnClickListener(v->{
            if(!foreground||GalleryAccess.access(host)==GalleryAccess.NONE||selected.isEmpty())return;
            List<Uri> chosen=selected.snapshot();
            finish(()->actions.sendPhotos(chosen));
        });
        selectionBar.setVisibility(View.GONE);panel.addView(selectionBar,new LinearLayout.LayoutParams(-1,-2));

        View divider=new View(host);divider.setBackgroundColor(edge);panel.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        LinearLayout bottom=row();bottom.setPadding(0,dp(7),0,0);
        tile(bottom,"Fotocamera","camera",actions::camera);
        tile(bottom,"File","file",actions::file);
        tile(bottom,"Posizione","location",actions::position);
        tile(bottom,"Contatto","profile",actions::contact);
        panel.addView(bottom,new LinearLayout.LayoutParams(-1,dp(69)));
        setContentView(panel);
        Window w=getWindow();
        if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setGravity(Gravity.BOTTOM);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.40f);if(secure)w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);w.setNavigationBarColor(surface);w.getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
        setCanceledOnTouchOutside(true);
    }

    void open(){
        show();Window w=getWindow();
        int screenPx=host.getResources().getDisplayMetrics().heightPixels;
        boolean compact=host.getResources().getConfiguration().screenHeightDp<480;
        int height=Math.min(dp(560),Math.round(screenPx*(compact?.91f:.64f)));
        if(w!=null)w.setLayout(-1,Math.max(dp(224),height));
        resumeGallery();
    }
    private int dp(float v){return Math.round(v*host.getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable corners(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);float n=dp(24);d.setCornerRadii(new float[]{n,n,n,n,0,0,0,0});return d;}
    private TextView text(String value,int sp,int color,boolean bold){TextView v=new TextView(host);v.setText(value);v.setTextSize(sp);v.setTextColor(color);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return v;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(host);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private void tile(LinearLayout bottom,String title,String kind,Runnable run){
        LinearLayout tile=new LinearLayout(host);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);Glyph icon=new Glyph(host,kind,accent);icon.setBackground(shape(soft,14));tile.addView(icon,new LinearLayout.LayoutParams(dp(40),dp(40)));
        TextView label=text(title,11,ink,true);label.setGravity(Gravity.CENTER);label.setMaxLines(1);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);tile.addView(label,lp);tile.setContentDescription(title);tile.setOnClickListener(v->finish(run));bottom.addView(tile,new LinearLayout.LayoutParams(0,-1,1));
    }
    private void finish(Runnable action){dismiss();action.run();}

    private void updateSelection(){
        int n=selected.size();selectionBar.setVisibility(n>0?View.VISIBLE:View.GONE);count.setText(n==1?"1 foto selezionata":n+" foto selezionate");sendButton.setContentDescription("Invia "+n+" foto");
    }
    private void status(String title,String detail,boolean offerGrant){
        grid.setVisibility(View.GONE);placeholderScroll.setVisibility(View.VISIBLE);placeholder.removeAllViews();
        TextView heading=text(title,17,ink,true);heading.setGravity(Gravity.CENTER);placeholder.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        if(!detail.isEmpty()){TextView hint=text(detail,13,muted,false);hint.setGravity(Gravity.CENTER);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);placeholder.addView(hint,lp);}
        if(offerGrant){TextView b=text("Consenti accesso alle foto",14,Color.WHITE,true);b.setGravity(Gravity.CENTER);b.setBackground(shape(primary,18));b.setPadding(dp(12),0,dp(12),0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(45));lp.topMargin=dp(14);placeholder.addView(b,lp);b.setOnClickListener(v->actions.requestGallery());}
    }
    void suspendGallery(){
        foreground=false;generation++;
        if(queryCancellation!=null){queryCancellation.cancel();queryCancellation=null;}
        thumbWorker.getQueue().clear();for(int i=0;i<grid.getChildCount();i++){View v=grid.getChildAt(i);if(v instanceof Cell)((Cell)v).picture.setImageDrawable(null);}cache.evictAll();items.clear();selected.clear();adapter.notifyDataSetChanged();updateSelection();permissionAction.setVisibility(View.GONE);status("Foto recenti","",false);
    }
    void resumeGallery(){
        if(closed||!isShowing())return;
        suspendGallery();foreground=true;
        int access=GalleryAccess.access(host);
        if(access==GalleryAccess.NONE){description.setText("Accesso su richiesta");status("Mostra la tua galleria","Consenti l’accesso alle immagini oppure usa Altre foto senza concedere il permesso.",true);return;}
        description.setText(access==GalleryAccess.PARTIAL?"Solo foto autorizzate":"Seleziona le foto da inviare");
        permissionAction.setVisibility(access==GalleryAccess.PARTIAL?View.VISIBLE:View.GONE);
        status("Caricamento…","",false);final int epoch=generation;CancellationSignal signal=new CancellationSignal();queryCancellation=signal;
        queryWorker.execute(()->{
            try{
                List<Uri> recent=GalleryAccess.recent(host,signal);
                host.runOnUiThread(()->{
                    if(!current(epoch))return;
                    items.clear();items.addAll(recent);adapter.notifyDataSetChanged();grid.setSelection(0);
                    if(items.isEmpty())status("Nessuna foto disponibile","Usa Altre foto o scatta una nuova immagine.",false);
                    else{placeholderScroll.setVisibility(View.GONE);grid.setVisibility(View.VISIBLE);}
                });
            }catch(RuntimeException e){host.runOnUiThread(()->{if(current(epoch))status("Galleria non disponibile","Puoi comunque scegliere un’immagine con Altre foto.",GalleryAccess.access(host)==GalleryAccess.NONE);});}
        });
    }
    private boolean current(int epoch){return !closed&&foreground&&generation==epoch&&GalleryAccess.access(host)!=GalleryAccess.NONE;}
    @Override protected void onStop(){
        // Dismissal invalidates every pending gallery read and clears local memory.
        suspendGallery();closed=true;queryWorker.shutdownNow();thumbWorker.shutdownNow();super.onStop();
    }

    private final class GalleryAdapter extends BaseAdapter {
        @Override public int getCount(){return items.size();}
        @Override public Object getItem(int position){return items.get(position);}
        @Override public long getItemId(int position){return position;}
        @Override public View getView(int position,View convertView,ViewGroup parent){
            Cell cell=convertView instanceof Cell?(Cell)convertView:new Cell();
            Uri uri=items.get(position);cell.uri=uri;cell.picture.setImageDrawable(null);
            int columnWidth=grid.getColumnWidth();int height=columnWidth>0?columnWidth:Math.max(dp(72),(host.getResources().getDisplayMetrics().widthPixels-dp(24+(columns-1)*3))/columns);
            cell.setLayoutParams(new AbsListView.LayoutParams(-1,height));cell.setContentDescription("Foto "+(position+1)+(selected.contains(uri)?", selezionata":", non selezionata"));
            int order=selected.ordinal(uri);
            GradientDrawable badge=shape(order>0?primary:0x66000000,13);badge.setStroke(dp(1.5f),Color.WHITE);cell.badge.setBackground(badge);cell.badge.setText(order>0?String.valueOf(order):"");
            Bitmap hit=cache.get(uri);if(hit!=null)cell.picture.setImageBitmap(hit);else{
                final int epoch=generation;final int size=Math.min(320,height);
                thumbWorker.execute(()->{
                    if(closed||!foreground||generation!=epoch)return;
                    try{
                        Bitmap picture=GalleryAccess.thumbnail(host,uri,size);if(picture==null)return;
                        host.runOnUiThread(()->{if(current(epoch)){cache.put(uri,picture);if(uri.equals(cell.uri))cell.picture.setImageBitmap(picture);}else if(!picture.isRecycled())picture.recycle();});
                    }catch(Exception|OutOfMemoryError ignored){}
                });
            }
            return cell;
        }
    }
    private final class Cell extends FrameLayout {
        final ImageView picture;
        final TextView badge;
        Uri uri;
        Cell(){super(host);setBackgroundColor(soft);setClipToOutline(true);picture=new ImageView(host);picture.setScaleType(ImageView.ScaleType.CENTER_CROP);addView(picture,new FrameLayout.LayoutParams(-1,-1));badge=text("",12,Color.WHITE,true);badge.setGravity(Gravity.CENTER);FrameLayout.LayoutParams b=new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.TOP|Gravity.RIGHT);b.setMargins(0,dp(7),dp(7),0);addView(badge,b);}
    }
}
