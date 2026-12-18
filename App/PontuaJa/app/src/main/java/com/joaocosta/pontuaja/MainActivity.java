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
    private static final int BG=0xff090f1d, PANEL=0xff131e2d, BORDER=0xff25354a,
            MUTED=0xffa2b1c6, ORANGE=0xffff9145, WHITE=0xfff8faff,
            GREEN=0xff44d899, RED=0xffff777d, BLUE=0xff55adff;
    private static final UUID SPP=UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private LinearLayout root, body, headerSlot, nav;
    private ScrollView scroll;
    private int renderedPage=-1;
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
    GradientDrawable gradient(int start,int end,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{start,end});d.setCornerRadius(dp(radius));return d;}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void add(LinearLayout p,View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(gap);p.addView(v,lp);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void space(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return t;}
    TextView center(String s,int size,int color,boolean bold){TextView t=label(s,size,color,bold);t.setGravity(Gravity.CENTER);return t;}
    TextView heading(String s,int size){TextView t=label(s,size,WHITE,true);t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));return t;}
    LinearLayout card(LinearLayout parent,int edge){LinearLayout c=column();pad(c,17,17);c.setBackground(shape(PANEL,24,edge));add(parent,c,12);return c;}
    void section(LinearLayout p,String title){add(p,heading(title,17),10);}
    TextView action(String s,int color,int foreground,Runnable r){TextView t=center(s,14,foreground,true);t.setMinHeight(dp(46));pad(t,11,8);t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(color,23,0),null));t.setOnClickListener(v->r.run());return t;}
    LinearLayout iconAction(String s,int icon,int color,int foreground,Runnable r){
        LinearLayout l=row();l.setGravity(Gravity.CENTER);l.setMinimumHeight(dp(50));pad(l,10,8);
        IconView glyph=new IconView(icon,foreground);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(19),dp(19));ip.rightMargin=dp(8);l.addView(glyph,ip);
        l.addView(label(s,14,foreground,true));l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(color,25,0),null));l.setOnClickListener(v->r.run());l.setContentDescription(s);return l;
    }
    void button(LinearLayout p,String s,int color,int foreground,Runnable r){add(p,action(s,color,foreground,r),10);}
    void pair(LinearLayout p,View x,View y,int gap){LinearLayout line=row();LinearLayout.LayoutParams first=new LinearLayout.LayoutParams(0,-2,1);first.rightMargin=dp(10);line.addView(x,first);line.addView(y,new LinearLayout.LayoutParams(0,-2,1));add(p,line,gap);}
    TextView capsule(String s,int color,int bg){TextView t=label(s,11,color,true);pad(t,10,6);t.setBackground(shape(bg,30,0));return t;}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        if(Build.VERSION.SDK_INT>=29){getWindow().setStatusBarContrastEnforced(false);getWindow().setNavigationBarContrastEnforced(false);}
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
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
    TextView wordmark(int size){TextView word=heading("PontuaJá",size);word.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD_ITALIC));SpannableString mark=new SpannableString("PontuaJá");mark.setSpan(new ForegroundColorSpan(ORANGE),6,8,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);word.setText(mark);return word;}
    void splash(){LinearLayout s=column();s.setGravity(Gravity.CENTER);s.addView(ball(96));space(s,14);s.addView(wordmark(40));installRoot(s,20,12,12);}
    void makeShell(){
        root=column();headerSlot=column();add(root,headerSlot,12);
        scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=column();body.setPadding(0,0,0,dp(8));scroll.addView(body);
        nav=row();pad(nav,5,5);nav.setBackground(shape(0xff172335,30,0));
        LinearLayout.LayoutParams navLp=new LinearLayout.LayoutParams(-1,-2);navLp.topMargin=dp(6);root.addView(nav,navLp);
        installRoot(root,16,8,8);
    }
    void render(){
        if(destroyed)return;scoreOne=scoreTwo=logView=statMatches=statRecord=null;ring=null;
        if(root==null)makeShell();boolean changed=renderedPage!=page;
        headerSlot.removeAllViews();
        LinearLayout top=row();top.addView(ball(38));LinearLayout.LayoutParams textLp=new LinearLayout.LayoutParams(0,-2,1);textLp.leftMargin=dp(10);
        top.addView(wordmark(26),textLp);
        TextView tag=capsule(simulation?"DEMO":connected?"ONLINE":"OFFLINE",simulation?ORANGE:connected?GREEN:MUTED,simulation?0xff3a2a27:connected?0xff15372f:0xff202c3d);
        top.addView(tag);add(headerSlot,top,0);
        body.animate().cancel();body.setAlpha(1f);body.setTranslationY(0);body.removeAllViews();
        if(page==0)home();else if(page==1)players();else if(page==2)historyPage();else settings();
        if(changed){
            scroll.scrollTo(0,0);drawNav();
            if(renderedPage!=-1){body.setAlpha(0f);body.setTranslationY(dp(8));body.animate().alpha(1f).translationY(0).setDuration(210).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
        }
        renderedPage=page;
    }
    void drawNav(){
        nav.removeAllViews();String[] navLabels={"Jogo","Jogadores","Histórico","Definições"};
        for(int i=0;i<4;i++){final int k=i;boolean active=i==page;LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setMinimumHeight(dp(57));
            LinearLayout chip=row();chip.setGravity(Gravity.CENTER);chip.setBackground(shape(active?0xff453124:Color.TRANSPARENT,20,0));
            chip.addView(new IconView(i,active?ORANGE:MUTED),new LinearLayout.LayoutParams(dp(23),dp(23)));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(55),dp(30));cp.bottomMargin=dp(3);item.addView(chip,cp);
            item.addView(center(navLabels[i],10,active?ORANGE:MUTED,active));item.setContentDescription(navLabels[i]);item.setOnClickListener(v->{if(page!=k){page=k;render();}});nav.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }
    }
    void home(){
        LinearLayout statusBox=row();pad(statusBox,12,9);statusBox.setBackground(shape(PANEL,24,0));
        View dot=new View(this);dot.setBackground(shape(simulation?ORANGE:connected?GREEN:MUTED,10,0));LinearLayout.LayoutParams dpDot=new LinearLayout.LayoutParams(dp(8),dp(8));dpDot.rightMargin=dp(8);statusBox.addView(dot,dpDot);
        String state=simulation?"Modo demonstração":connection;TextView status=label(state,13,WHITE,true);statusBox.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        TextView link=action(simulation||connected?"Sair":connection.equals("A ligar…")?"Cancelar":"Ligar HC-05",0xff26364a,WHITE,()->{
            if(simulation||connected||connection.equals("A ligar…")){disconnect();simulation=false;running=false;matchStarted=false;render();}else connect();
        });link.setMinHeight(dp(35));statusBox.addView(link,new LinearLayout.LayoutParams(-2,-2));add(body,statusBox,14);
        if(!connected&&!simulation){
            section(body,"Última partida");LinearLayout last=card(body,0);JSONObject j=history.optJSONObject(0);
            scoreRow(last,j==null?p1:j.optString("p1"),j==null?p2:j.optString("p2"),j==null?"—":fmt(j.optInt("a")),j==null?"—":fmt(j.optInt("b")),false);
            add(last,center(j==null?"Sem partidas registadas":j.optString("date")+" · Demonstração",12,MUTED,false),0);
            add(body,iconAction("Experimentar demonstração",4,ORANGE,BG,()->{disconnect();simulation=true;running=false;matchStarted=false;saved=false;a=b=0;seconds=60;render();}),14);
        }else{
            LinearLayout board=column();pad(board,16,16);board.setBackground(gradient(0xff202d40,0xff131e2d,28));add(body,board,12);
            LinearLayout title=row();TextView modeTitle=heading(free?"Modo livre":"Competição",19);title.addView(modeTitle,new LinearLayout.LayoutParams(0,-2,1));title.addView(capsule(free?"SEM LIMITE":"60 SEG",ORANGE,0xff3d2c25));add(board,title,9);
            LinearLayout timerLine=row();timerLine.setGravity(Gravity.CENTER);ring=new Ring();timerLine.addView(ring,new LinearLayout.LayoutParams(dp(108),dp(108)));add(board,timerLine,10);
            scoreRow(board,p1,p2,simulation?fmt(a):"—",simulation?fmt(b):"—",true);
            if(!simulation)add(board,center("A aguardar dados do Arduino",11,MUTED,false),10);
            LinearLayout segmented=row();pad(segmented,4,4);segmented.setBackground(shape(0xff101a28,25,0));
            TextView comp=action("Competição",free?Color.TRANSPARENT:ORANGE,free?MUTED:BG,()->mode(false));
            TextView livre=action("Livre",free?ORANGE:Color.TRANSPARENT,free?BG:MUTED,()->mode(true));comp.setMinHeight(dp(37));livre.setMinHeight(dp(37));
            segmented.addView(comp,new LinearLayout.LayoutParams(0,-2,1));segmented.addView(livre,new LinearLayout.LayoutParams(0,-2,1));add(board,segmented,0);
            pair(body,iconAction("Iniciar",4,GREEN,BG,()->start()),iconAction("Reiniciar",5,0xff351f2b,RED,()->reset()),10);
            add(body,iconAction(simulation?"Terminar partida":"Terminar",6,0xff1d2b3d,WHITE,()->stop()),10);
            if(simulation)pair(body,iconAction("Cesto 1",7,0xff1a293b,WHITE,()->basket(1)),iconAction("Cesto 2",7,0xff1a293b,WHITE,()->basket(2)),14);
        }
        section(body,"Estatísticas de demonstração");LinearLayout left=column(),right=column();
        left.setBackground(shape(PANEL,22,0));right.setBackground(shape(PANEL,22,0));pad(left,14,14);pad(right,14,14);
        add(left,label("Partidas",12,MUTED,false),8);statMatches=heading("0",27);add(left,statMatches,0);
        add(right,label("Recorde",12,MUTED,false),8);statRecord=label("0",27,ORANGE,true);add(right,statRecord,0);pair(body,left,right,4);updateStats();
    }
    void scoreRow(LinearLayout board,String n1,String n2,String s1,String s2,boolean live){
        LinearLayout r=row();r.setGravity(Gravity.CENTER);LinearLayout left=player(n1,s1,live,1),right=player(n2,s2,live,2);
        r.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        if(live){View divider=new View(this);divider.setBackgroundColor(0xff344459);LinearLayout.LayoutParams sep=new LinearLayout.LayoutParams(dp(1),dp(60));sep.leftMargin=dp(6);sep.rightMargin=dp(6);r.addView(divider,sep);}
        else{TextView vs=center("vs",12,MUTED,true);r.addView(vs,new LinearLayout.LayoutParams(dp(36),-2));}
        r.addView(right,new LinearLayout.LayoutParams(0,-2,1));add(board,r,12);
    }
    LinearLayout player(String name,String value,boolean live,int index){
        LinearLayout c=column();pad(c,4,5);TextView n=center(name,13,MUTED,true);n.setSingleLine(true);n.setEllipsize(TextUtils.TruncateAt.END);add(c,n,5);
        TextView s=center(value,40,index==1?ORANGE:WHITE,true);s.setTypeface(Typeface.create("sans-serif-black",Typeface.NORMAL));s.setSingleLine(true);s.setAutoSizeTextTypeUniformWithConfiguration(22,40,1,android.util.TypedValue.COMPLEX_UNIT_SP);add(c,s,3);add(c,center("pontos",10,MUTED,false),0);if(live){if(index==1)scoreOne=s;else scoreTwo=s;}return c;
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

    void pageTitle(String title,String subtitle){add(body,heading(title,28),6);add(body,label(subtitle,14,MUTED,false),20);}
    void players(){
        pageTitle("Jogadores","Personaliza os nomes para a próxima partida.");
        LinearLayout c=card(body,0);
        add(c,label("Jogador 1",14,ORANGE,true),8);EditText e1=field(c,p1,"Nome do jogador 1");
        space(c,5);View line=new View(this);line.setBackgroundColor(BORDER);c.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));space(c,14);
        add(c,label("Jogador 2",14,WHITE,true),8);EditText e2=field(c,p2,"Nome do jogador 2");
        add(c,iconAction("Guardar nomes",8,ORANGE,BG,()->{p1=e1.getText().toString().trim();p2=e2.getText().toString().trim();if(p1.isEmpty())p1="Jogador 1";if(p2.isEmpty())p2="Jogador 2";getPreferences(0).edit().putString("p1",p1).putString("p2",p2).apply();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(e2.getWindowToken(),0);toast("Nomes guardados");render();}),0);
    }
    EditText field(LinearLayout c,String val,String hint){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setText(val);e.setHint(hint);e.setTextSize(15);e.setMinHeight(dp(50));pad(e,15,12);e.setBackground(shape(0xff0f1926,19,0));add(c,e,14);return e;}
    void historyPage(){
        pageTitle("Histórico",history.length()==1?"1 partida de demonstração":history.length()+" partidas de demonstração");
        if(history.length()==0){
            LinearLayout c=card(body,0);c.setGravity(Gravity.CENTER_HORIZONTAL);space(c,12);
            LinearLayout chip=row();chip.setGravity(Gravity.CENTER);chip.setBackground(shape(0xff3a2a27,28,0));chip.addView(new IconView(2,ORANGE),new LinearLayout.LayoutParams(dp(30),dp(30)));c.addView(chip,new LinearLayout.LayoutParams(dp(58),dp(58)));space(c,15);
            add(c,center("Ainda sem partidas",20,WHITE,true),9);add(c,center("Inicia um jogo para preencher o histórico.",13,MUTED,false),16);button(c,"Voltar ao jogo",ORANGE,BG,()->{page=0;render();});return;
        }
        for(int i=0;i<history.length();i++){JSONObject j=history.optJSONObject(i);if(j==null)continue;LinearLayout c=card(body,0);LinearLayout top=row();top.addView(label(j.optString("date"),12,MUTED,false),new LinearLayout.LayoutParams(0,-2,1));top.addView(capsule(j.optString("mode"),ORANGE,0xff3b2b26));add(c,top,14);
            scoreRow(c,j.optString("p1"),j.optString("p2"),fmt(j.optInt("a")),fmt(j.optInt("b")),false);
            String win=j.optInt("a")==j.optInt("b")?"Empate":"Vencedor: "+j.optString(j.optInt("a")>j.optInt("b")?"p1":"p2");add(c,label(win,13,GREEN,true),0);}
    }
    void settings(){
        pageTitle("Definições","Gerir a ligação ao marcador.");
        LinearLayout c=card(body,0);section(c,"Bluetooth");add(c,label(connection,14,connected?GREEN:MUTED,true),15);
        add(c,iconAction("Selecionar dispositivo",9,ORANGE,BG,()->connect()),10);
        button(c,"Desligar Bluetooth",0xff233247,WHITE,()->{disconnect();render();});
        LinearLayout t=card(body,0);section(t,"Diagnóstico");EditText e=field(t,"","Mensagem de teste");pair(t,action("Enviar",0xff233247,WHITE,()->send(e.getText().toString())),action("STATUS",0xff233247,WHITE,()->send("STATUS")),12);
        logView=label(terminal.isEmpty()?"Sem mensagens":terminal,12,MUTED,false);logView.setTextIsSelectable(true);pad(logView,12,12);logView.setBackground(shape(0xff0c1623,16,0));add(t,logView,0);
        add(body,center("PontuaJá 3.0.1 · PAP 2026/2027",11,MUTED,false),0);
    }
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
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(4));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xff3c4b60);c.drawCircle(cx,cy,r,p);
            p.setColor(ORANGE);float progress=simulation?(free?1f:running?Math.max(0f,Math.min(1f,(deadline-SystemClock.elapsedRealtime())/60000f)):seconds/60f):0f;c.drawArc(cx-r,cy-r,cx+r,cy+r,-90,360*progress,false,p);
            String time=simulation?(free?"∞":String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60)):"--:--";
            p.setStyle(Paint.Style.FILL);p.setColor(WHITE);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp(24));c.drawText(time,cx,cy+dp(3),p);
            p.setColor(MUTED);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));p.setTextSize(dp(9));c.drawText(simulation?(running?"EM JOGO":saved?"FIM":"TEMPO"):"SEM DADOS",cx,cy+dp(20),p);
            setContentDescription("Tempo: "+time);
        }
    }
    class IconView extends View {
        final int index,color;Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        IconView(int i,int col){super(MainActivity.this);index=i;color=col;}
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.75f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            Path path=new Path();
            switch(index){
                case 0:
                    path.moveTo(3,10.5f);path.lineTo(12,3);path.lineTo(21,10.5f);path.lineTo(21,19);path.quadTo(21,21,19,21);path.lineTo(15,21);path.lineTo(15,15);path.quadTo(15,14,14,14);path.lineTo(10,14);path.quadTo(9,14,9,15);path.lineTo(9,21);path.lineTo(5,21);path.quadTo(3,21,3,19);path.close();c.drawPath(path,p);break;
                case 1:
                    c.drawCircle(9,7,3.2f,p);path.moveTo(2.5f,20);path.lineTo(2.5f,18);path.cubicTo(2.5f,12,15.5f,12,15.5f,18);path.lineTo(15.5f,20);path.moveTo(16.7f,4.2f);path.cubicTo(20.8f,4.2f,20.8f,10.1f,16.7f,10.1f);path.moveTo(18,13.4f);path.cubicTo(20.5f,14,21.5f,15.4f,21.5f,18);path.lineTo(21.5f,20);c.drawPath(path,p);break;
                case 2:
                    c.drawArc(3,3,21,21,-140,320,false,p);path.moveTo(3,3.3f);path.lineTo(3,8.5f);path.lineTo(8.2f,8.5f);path.moveTo(12,7);path.lineTo(12,12);path.lineTo(15.8f,14.4f);c.drawPath(path,p);break;
                case 3:
                    for(int i=0;i<40;i++){double angle=-Math.PI/2+i*Math.PI/20;float radius=(i%5==1||i%5==2||i%5==3)?10:8;float x=12+radius*(float)Math.cos(angle),y=12+radius*(float)Math.sin(angle);if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}path.close();c.drawPath(path,p);c.drawCircle(12,12,3.5f,p);break;
                case 4:
                    p.setStyle(Paint.Style.FILL);path.moveTo(8,4.5f);path.lineTo(20,12);path.lineTo(8,19.5f);path.close();c.drawPath(path,p);break;
                case 5:
                    c.drawArc(4,4,20,20,180,300,false,p);path.moveTo(4,5.5f);path.lineTo(4,12);path.lineTo(10.5f,12);c.drawPath(path,p);break;
                case 6:
                    p.setStyle(Paint.Style.FILL);c.drawRoundRect(6,6,18,18,2,2,p);break;
                case 7:
                    c.drawLine(12,5,12,19,p);c.drawLine(5,12,19,12,p);break;
                case 8:
                    path.moveTo(5,12);path.lineTo(10,17);path.lineTo(19,7);c.drawPath(path,p);break;
                case 9:
                    path.moveTo(6,6);path.lineTo(18,18);path.lineTo(12,22);path.lineTo(12,2);path.lineTo(18,6);path.lineTo(6,18);c.drawPath(path,p);break;
            }c.restore();}
    }
}
