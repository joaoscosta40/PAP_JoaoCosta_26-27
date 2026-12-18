package com.joaocosta.pontuaja;

import android.animation.ValueAnimator;
import android.app.*;
import android.bluetooth.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class MainActivity extends Activity {
    private static final int BG=0xff090f1d, PANEL=0xff111e30, BORDER=0xff29405b,
            MUTED=0xffa6b8cf, ORANGE=0xffff822b, WHITE=0xfff8faff,
            GREEN=0xff19b95c, RED=0xffe43e3e, BLUE=0xff55adff;
    private static final UUID SPP=UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private LinearLayout root, body;
    private TextView scoreOne, scoreTwo, logView, statMatches, statRecord;
    private Ring ring;
    private int page=0, a=0, b=0, seconds=60;
    private boolean free=false, running=false, simulation=false, matchStarted=false, saved=false;
    private long deadline=0;
    private String p1, p2, connection="Marcador desligado", terminal="";
    private JSONArray history=new JSONArray();
    private final Handler h=new Handler(Looper.getMainLooper());
    private final ExecutorService sender=Executors.newSingleThreadExecutor();
    private volatile BluetoothSocket socket;
    private volatile int generation=0;
    private volatile boolean connected=false;
    private boolean destroyed=false;

    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius,int border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    GradientDrawable gradient(int start,int end,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{start,end});d.setCornerRadius(dp(radius));return d;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(gap);p.addView(v,lp);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    TextView center(String s,int size,int color,boolean bold){TextView t=label(s,size,color,bold);t.setGravity(Gravity.CENTER);return t;}
    LinearLayout card(LinearLayout parent,int edge){LinearLayout c=column();pad(c,12,12);c.setBackground(shape(PANEL,16,edge));add(parent,c,10);return c;}
    void header(LinearLayout p,String title){add(p,label(title,13,MUTED,true),10);}
    TextView action(String s,int color,int foreground,Runnable r){TextView t=center(s,14,foreground,true);t.setMinHeight(dp(44));pad(t,8,8);t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(color,11,0),null));t.setOnClickListener(v->r.run());return t;}
    void button(LinearLayout p,String s,int color,int foreground,Runnable r){add(p,action(s,color,foreground,r),8);}
    void pair(LinearLayout p,View x,View y,int gap){LinearLayout line=row();LinearLayout.LayoutParams first=new LinearLayout.LayoutParams(0,-2,1);first.rightMargin=dp(8);line.addView(x,first);line.addView(y,new LinearLayout.LayoutParams(0,-2,1));add(p,line,gap);}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        if(Build.VERSION.SDK_INT>=29){getWindow().setStatusBarContrastEnforced(false);getWindow().setNavigationBarContrastEnforced(false);}
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        getWindow().getDecorView().setSystemUiVisibility(0);
        p1=getPreferences(0).getString("p1","Jogador 1");p2=getPreferences(0).getString("p2","Jogador 2");
        try{history=new JSONArray(getPreferences(0).getString("matches","[]"));}catch(Exception ignored){}
        if(state==null){splash();h.postDelayed(()->{if(!destroyed)render();},480);}else render();
        h.post(tick);
    }
    void installRoot(LinearLayout view,int horizontal,int top,int bottom){
        view.setBackgroundColor(BG);view.setPadding(dp(horizontal),dp(top),dp(horizontal),dp(bottom));
        if(Build.VERSION.SDK_INT>=30){
            view.setOnApplyWindowInsetsListener((v,insets)->{
                Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                Insets ime=insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(dp(horizontal)+bars.left,dp(top)+bars.top,dp(horizontal)+bars.right,dp(bottom)+Math.max(bars.bottom,ime.bottom));
                return insets;
            });
        }
        setContentView(view);view.requestApplyInsets();
    }
    ImageView ball(int size){ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.ic_ball);icon.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));icon.setContentDescription("Logótipo PontuaJá");return icon;}
    LinearLayout brand(int logoSize,int wordSize){
        LinearLayout l=column();l.setGravity(Gravity.CENTER_HORIZONTAL);l.addView(ball(logoSize));
        TextView word=center("PontuaJá",wordSize,WHITE,true);word.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD_ITALIC));
        SpannableString mark=new SpannableString("PontuaJá");mark.setSpan(new ForegroundColorSpan(ORANGE),6,8,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);word.setText(mark);
        add(l,word,4);TextView subtitle=center("BASKETBALL / ARCADE",10,MUTED,true);subtitle.setLetterSpacing(.15f);add(l,subtitle,0);return l;
    }
    void splash(){LinearLayout s=column();s.setGravity(Gravity.CENTER);s.addView(brand(116,40));installRoot(s,20,12,12);}
    void render(){
        if(destroyed)return;scoreOne=scoreTwo=logView=statMatches=statRecord=null;ring=null;
        root=column();installRoot(root,14,6,6);
        if(page==0){add(root,brand(50,29),14);}else{
            LinearLayout top=row();top.addView(ball(35));TextView t=label(new String[]{"Jogo","Jogadores","Histórico","Definições"}[page],25,WHITE,true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(10);top.addView(t,lp);add(root,top,14);
        }
        ScrollView sc=new ScrollView(this);sc.setFillViewport(false);sc.setClipToPadding(false);sc.setVerticalScrollBarEnabled(false);
        root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));body=column();body.setPadding(0,0,0,dp(8));sc.addView(body);
        if(page==0)home();else if(page==1)players();else if(page==2)historyPage();else settings();
        LinearLayout nav=row();nav.setBackground(shape(PANEL,14,BORDER));pad(nav,4,4);
        String[] navLabels={"Jogo","Jogadores","Histórico","Definições"};
        for(int i=0;i<4;i++){final int k=i;LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setMinimumHeight(dp(51));if(i==page)item.setBackground(shape(0xff263044,10,0));
            IconView glyph=new IconView(i,i==page?ORANGE:MUTED);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(23),dp(23));ip.bottomMargin=dp(4);item.addView(glyph,ip);
            item.addView(center(navLabels[i],10,i==page?ORANGE:MUTED,true));item.setContentDescription(navLabels[i]);item.setOnClickListener(v->{page=k;render();});nav.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }add(root,nav,0);
    }
    void home(){
        LinearLayout statusBox=row();pad(statusBox,10,8);statusBox.setBackground(shape(PANEL,12,BORDER));
        String state=simulation?"Demonstração":connection;TextView status=label("●  "+state,13,simulation?ORANGE:connected?GREEN:MUTED,true);statusBox.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        TextView link=action(simulation||connected?"Sair":connection.equals("A ligar…")?"Cancelar":"Ligar HC-05",0xff20344e,WHITE,()->{
            if(simulation||connected||connection.equals("A ligar…")){disconnect();simulation=false;running=false;matchStarted=false;render();}else connect();
        });statusBox.addView(link,new LinearLayout.LayoutParams(-2,-2));add(body,statusBox,10);
        if(!connected&&!simulation){
            LinearLayout last=card(body,ORANGE);header(last,"ÚLTIMA PARTIDA");JSONObject j=history.optJSONObject(0);
            scoreRow(last,j==null?p1:j.optString("p1"),j==null?p2:j.optString("p2"),j==null?"—":String.valueOf(j.optInt("a")),j==null?"—":String.valueOf(j.optInt("b")),false);
            add(last,center(j==null?"Sem partidas registadas":j.optString("date")+" • Demonstração",12,MUTED,false),0);
            button(body,"Experimentar demonstração",0xff22344c,WHITE,()->{disconnect();simulation=true;running=false;matchStarted=false;saved=false;a=b=0;seconds=60;render();});
        }else{
            LinearLayout board=card(body,ORANGE);
            add(board,center(free?"MODO LIVRE":"COMPETIÇÃO · 60 SEGUNDOS",11,MUTED,true),12);
            scoreRow(board,p1,p2,simulation?fmt(a):"—",simulation?fmt(b):"—",true);
            if(!simulation)add(board,center("A aguardar dados do Arduino",11,MUTED,false),8);
            pair(board,action("Competição",free?0xff24354b:ORANGE,free?WHITE:BG,()->mode(false)),action("Livre",free?ORANGE:0xff24354b,free?BG:WHITE,()->mode(true)),0);
            pair(body,action("▶  START",GREEN,BG,()->start()),action("↻  RESET",RED,WHITE,()->reset()),8);
            button(body,simulation?"Terminar partida":"STOP",0xff20344e,WHITE,()->stop());
            if(simulation)pair(body,action("+ Cesto 1",0xff22344c,WHITE,()->basket(1)),action("+ Cesto 2",0xff22344c,WHITE,()->basket(2)),8);
        }
        LinearLayout stats=card(body,BORDER);header(stats,"ESTATÍSTICAS DE DEMONSTRAÇÃO");LinearLayout left=column(),right=column();
        statMatches=center("0",24,WHITE,true);statRecord=center("0",24,ORANGE,true);add(left,statMatches,4);add(left,center("Partidas",11,MUTED,false),0);add(right,statRecord,4);add(right,center("Recorde",11,MUTED,false),0);pair(stats,left,right,0);updateStats();
    }
    void scoreRow(LinearLayout board,String n1,String n2,String s1,String s2,boolean live){
        LinearLayout r=row();r.setGravity(Gravity.CENTER);LinearLayout left=player(n1,s1,live,1),right=player(n2,s2,live,2);
        r.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        if(live){ring=new Ring();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(104),dp(104));lp.leftMargin=dp(5);lp.rightMargin=dp(5);r.addView(ring,lp);}
        else{TextView vs=center("VS",11,MUTED,true);r.addView(vs,new LinearLayout.LayoutParams(dp(34),-2));}
        r.addView(right,new LinearLayout.LayoutParams(0,-2,1));add(board,r,12);
    }
    LinearLayout player(String name,String value,boolean live,int index){
        LinearLayout c=column();pad(c,5,12);c.setBackground(shape(0xff091421,11,BORDER));TextView n=center(name,12,WHITE,true);n.setSingleLine(true);n.setEllipsize(TextUtils.TruncateAt.END);add(c,n,9);
        TextView s=center(value,30,ORANGE,true);s.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));s.setSingleLine(true);s.setAutoSizeTextTypeUniformWithConfiguration(18,30,1,android.util.TypedValue.COMPLEX_UNIT_SP);add(c,s,4);add(c,center("PONTOS",9,MUTED,true),0);if(live){if(index==1)scoreOne=s;else scoreTwo=s;}return c;
    }
    String fmt(int n){return String.format(Locale.US,"%03d",n);}
    void mode(boolean value){if(simulation){if(running){toast("Termina primeiro a partida");return;}free=value;seconds=60;render();}else{send(value?"LIVRE":"COMPETICAO");toast("Pedido de modo enviado");}}
    void start(){if(!simulation){send("START");return;}if(running){toast("A partida já começou");return;}a=b=0;seconds=60;deadline=SystemClock.elapsedRealtime()+60000;running=true;matchStarted=true;saved=false;refresh();}
    void reset(){if(!simulation){send("RESET");return;}running=false;matchStarted=false;saved=false;a=b=0;seconds=60;refresh();}
    void stop(){if(!simulation){send("STOP");return;}if(!matchStarted||saved){toast("Inicia uma partida primeiro");return;}running=false;save();refresh();}
    void basket(int player){if(!running){toast("Carrega em START");return;}if(player==1)a=Math.min(999,a+1);else b=Math.min(999,b+1);refresh();}
    final Runnable tick=new Runnable(){public void run(){if(destroyed)return;if(simulation&&running&&!free){long left=Math.max(0,deadline-SystemClock.elapsedRealtime());seconds=(int)((left+999)/1000);if(left==0){running=false;save();}refresh();}h.postDelayed(this,100);}};
    void refresh(){if(scoreOne!=null&&simulation)scoreOne.setText(fmt(a));if(scoreTwo!=null&&simulation)scoreTwo.setText(fmt(b));if(ring!=null)ring.invalidate();}
    void updateStats(){int best=0;for(int i=0;i<history.length();i++){JSONObject j=history.optJSONObject(i);if(j!=null)best=Math.max(best,Math.max(j.optInt("a"),j.optInt("b")));}if(statMatches!=null)statMatches.setText(String.valueOf(history.length()));if(statRecord!=null)statRecord.setText(String.valueOf(best));}
    void save(){if(!matchStarted||saved)return;try{JSONObject j=new JSONObject();j.put("p1",p1);j.put("p2",p2);j.put("a",a);j.put("b",b);j.put("mode",free?"Livre":"Competição");j.put("date",new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.getDefault()).format(new Date()));JSONArray next=new JSONArray();next.put(j);for(int i=0;i<history.length();i++)next.put(history.get(i));history=next;getPreferences(0).edit().putString("matches",history.toString()).apply();saved=true;updateStats();if(page==2)render();toast("Partida guardada");}catch(Exception e){toast("Não foi possível guardar a partida");}}
    void players(){LinearLayout c=card(body,BORDER);header(c,"NOMES DOS JOGADORES");add(c,label("Jogador 1",13,MUTED,true),6);EditText e1=field(c,p1,"");add(c,label("Jogador 2",13,MUTED,true),6);EditText e2=field(c,p2,"");button(c,"Guardar nomes",ORANGE,BG,()->{p1=e1.getText().toString().trim();p2=e2.getText().toString().trim();if(p1.isEmpty())p1="Jogador 1";if(p2.isEmpty())p2="Jogador 2";getPreferences(0).edit().putString("p1",p1).putString("p2",p2).apply();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(e2.getWindowToken(),0);toast("Nomes guardados");render();});}
    EditText field(LinearLayout c,String val,String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setText(val);e.setHint(hint);e.setTextSize(15);e.setMinHeight(dp(48));pad(e,12,10);e.setBackground(shape(BG,10,BORDER));add(c,e,12);return e;}
    void historyPage(){if(history.length()==0){LinearLayout c=card(body,BORDER);add(c,center("Ainda não existem partidas",18,WHITE,true),10);add(c,center("As partidas guardadas aparecem aqui.",13,MUTED,false),0);return;}for(int i=0;i<history.length();i++){JSONObject j=history.optJSONObject(i);if(j==null)continue;LinearLayout c=card(body,BORDER);header(c,j.optString("date")+" · "+j.optString("mode"));scoreRow(c,j.optString("p1"),j.optString("p2"),fmt(j.optInt("a")),fmt(j.optInt("b")),false);add(c,label("Demonstração · "+(j.optInt("a")==j.optInt("b")?"Empate":"Vencedor: "+j.optString(j.optInt("a")>j.optInt("b")?"p1":"p2")),12,MUTED,false),0);}}
    void settings(){LinearLayout c=card(body,BORDER);header(c,"BLUETOOTH");add(c,label(connection,16,connected?GREEN:MUTED,true),10);button(c,"Selecionar dispositivo",ORANGE,BG,()->connect());button(c,"Desligar Bluetooth",0xff22344c,WHITE,()->{disconnect();render();});LinearLayout t=card(body,BORDER);header(t,"DIAGNÓSTICO");EditText e=field(t,"","Mensagem de teste");pair(t,action("Enviar",0xff22344c,WHITE,()->send(e.getText().toString())),action("STATUS",0xff22344c,WHITE,()->send("STATUS")),8);logView=label(terminal.isEmpty()?"Sem mensagens":terminal,12,MUTED,false);logView.setTextIsSelectable(true);add(t,logView,0);add(body,center("PontuaJá 2.1.1 · PAP 2026/2027",11,MUTED,false),0);}
    void toast(String message){Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}
    void connect(){
        if(Build.VERSION.SDK_INT>=31&&checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"},1);return;}
        try{BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();if(adapter==null||!adapter.isEnabled()){toast("Ativa o Bluetooth nas definições do Android");return;}ArrayList<BluetoothDevice> devices=new ArrayList<>(adapter.getBondedDevices());if(devices.isEmpty()){toast("Emparelha primeiro o HC-05 nas definições");return;}String[] names=new String[devices.size()];for(int i=0;i<names.length;i++)names[i]=devices.get(i).getName()+" · "+devices.get(i).getAddress();new AlertDialog.Builder(this).setTitle("Escolher marcador").setItems(names,(d,i)->open(devices.get(i))).show();}catch(Exception e){toast("Bluetooth indisponível: "+e.getMessage());}
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==1&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)connect();}
    void open(BluetoothDevice device){
        disconnect();simulation=false;running=false;matchStarted=false;connection="A ligar…";render();final int token=generation;
        new Thread(()->{
            BluetoothSocket local=null;
            try{
                local=device.createRfcommSocketToServiceRecord(SPP);
                synchronized(this){if(token!=generation){local.close();return;}socket=local;}
                local.connect();if(token!=generation)return;
                runOnUiThread(()->{if(token==generation&&!destroyed){connected=true;connection="Marcador ligado";render();}});
                InputStream in=local.getInputStream();byte[] buffer=new byte[512];int n;
                while((n=in.read(buffer))!=-1){String message=new String(buffer,0,n,StandardCharsets.UTF_8);runOnUiThread(()->{if(token==generation&&!destroyed)append(message);});}
            }catch(Exception e){runOnUiThread(()->{if(token==generation&&!destroyed){append("\nLigação terminada: "+e.getMessage()+"\n");toast("Não foi possível manter a ligação ao HC-05");}});}
            finally{if(local!=null)try{local.close();}catch(Exception ignored){}synchronized(this){if(token==generation)socket=null;}runOnUiThread(()->{if(token==generation&&!destroyed){connected=false;connection="Marcador desligado";render();}});}
        },"pontuaja-bluetooth").start();
    }
    void append(String s){terminal+=s;if(terminal.length()>6000)terminal=terminal.substring(terminal.length()-6000);if(logView!=null)logView.setText(terminal);}
    void send(String s){BluetoothSocket local=socket;final int token=generation;if(!connected||local==null||!local.isConnected()){toast("Liga primeiro o HC-05");return;}if(s.trim().isEmpty())return;sender.execute(()->{try{if(token!=generation)return;local.getOutputStream().write((s+"\n").getBytes(StandardCharsets.UTF_8));local.getOutputStream().flush();runOnUiThread(()->{if(token==generation&&!destroyed)append("\n> "+s+"\n");});}catch(Exception e){runOnUiThread(()->{if(!destroyed)toast("Erro de envio");});}});}
    synchronized void disconnect(){generation++;connected=false;connection="Marcador desligado";BluetoothSocket old=socket;socket=null;if(old!=null)try{old.close();}catch(Exception ignored){}}
    @Override protected void onDestroy(){destroyed=true;h.removeCallbacksAndMessages(null);disconnect();sender.shutdownNow();super.onDestroy();}

    class Ring extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Ring(){super(MainActivity.this);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-dp(6);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(5));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xff30435b);c.drawCircle(cx,cy,r,p);
            p.setColor(ORANGE);float progress=simulation?(free?1f:running?Math.max(0f,Math.min(1f,(deadline-SystemClock.elapsedRealtime())/60000f)):seconds/60f):0f;
            c.drawArc(cx-r,cy-r,cx+r,cy+r,-90,360*progress,false,p);
            String time=simulation?(free?"∞":String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60)):"--:--";
            p.setStyle(Paint.Style.FILL);p.setColor(WHITE);p.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(24));c.drawText(time,cx,cy+dp(4),p);
            p.setColor(MUTED);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextSize(dp(10));c.drawText(simulation?(running?"EM JOGO":saved?"FIM":"TEMPO"):"SEM DADOS",cx,cy+dp(23),p);
            setContentDescription("Tempo: "+time);
        }
    }

    class IconView extends View {
        final int index,color;Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        IconView(int i,int col){super(MainActivity.this);index=i;color=col;}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            Path path=new Path();
            if(index==0){path.moveTo(3,10);path.lineTo(12,3);path.lineTo(21,10);path.moveTo(5.5f,9);path.lineTo(5.5f,21);path.lineTo(10,21);path.lineTo(10,15);path.lineTo(14,15);path.lineTo(14,21);path.lineTo(18.5f,21);path.lineTo(18.5f,9);c.drawPath(path,p);}
            else if(index==1){c.drawCircle(9,7,3,p);c.drawCircle(17,8,2.4f,p);c.drawArc(3,11,15,23,180,180,false,p);c.drawArc(13,12,22,22,200,160,false,p);}
            else if(index==2){c.drawArc(3,3,21,21,-138,318,false,p);path.moveTo(3,3);path.lineTo(3,8);path.lineTo(8,8);path.moveTo(3,8);path.lineTo(5.31f,5.98f);path.moveTo(12,7);path.lineTo(12,12);path.lineTo(15.7f,14);c.drawPath(path,p);}
            else{c.drawCircle(12,12,7.5f,p);c.drawCircle(12,12,3,p);for(int i=0;i<8;i++){double angle=i*Math.PI/4;c.drawLine(12+7.5f*(float)Math.cos(angle),12+7.5f*(float)Math.sin(angle),12+10.5f*(float)Math.cos(angle),12+10.5f*(float)Math.sin(angle),p);}}
            c.restore();}
    }
}
