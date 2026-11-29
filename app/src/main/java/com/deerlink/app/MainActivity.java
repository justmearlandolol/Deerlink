package com.deerlink.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int GREEN=0xff7d9d15;
    private int bg, surface, text, secondary, line, tint;
    private LinearLayout root, content;
    private TextView timerValue;
    private String page="home";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean visible;
    private final Runnable refresh=new Runnable() { public void run() { if (visible) { if (page.equals("home")) refreshTimer(); handler.postDelayed(this,1000); } } };
    private final BroadcastReceiver updates=new BroadcastReceiver() { @Override public void onReceive(Context c,Intent i) { if (visible) render(); } };
    private android.content.SharedPreferences prefs() { return getSharedPreferences(MonitorService.PREFS,MODE_PRIVATE); }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        int boot=Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,-1);
        if (prefs().getInt("boot",boot)!=boot) prefs().edit().putBoolean("enabled",false).putInt("phase",Core.OFF).putString("device","").apply();
        colors(); render();
    }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); colors(); render(); }
    @Override public void onResume() {
        super.onResume(); visible=true;
        if (Build.VERSION.SDK_INT>=33) registerReceiver(updates,new IntentFilter(MonitorService.UPDATE),Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(updates,new IntentFilter(MonitorService.UPDATE));
        render(); handler.postDelayed(refresh,1000);
    }
    @Override public void onPause() { visible=false; handler.removeCallbacks(refresh); unregisterReceiver(updates); super.onPause(); }
    private void colors() {
        boolean dark=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=dark?0xff171915:0xfffafbf8; surface=dark?0xff252820:Color.WHITE; text=dark?0xfff4f5ef:0xff171a14;
        secondary=dark?0xffb7bcb0:0xff6b7280; line=dark?0xff353a30:0xffe9ebe5; tint=dark?0xff303d1c:0xffe8f0d5;
        getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private int dp(float n) { return (int)(getResources().getDisplayMetrics().density*n+0.5f); }
    private GradientDrawable shape(int color,int radius) { GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private TextView label(String s,int size,int color,boolean bold) { TextView v=new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color); if (bold) v.setTypeface(null,Typeface.BOLD); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l=new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private void padding(View v,int h,int vert) { v.setPadding(dp(h),dp(vert),dp(h),dp(vert)); }
    private void addGap(LinearLayout parent,int height) { Space s=new Space(this); parent.addView(s,new LinearLayout.LayoutParams(1,dp(height))); }
    private void render() {
        colors(); timerValue=null; root=column(); root.setBackgroundColor(bg); setContentView(root);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(false); scroll.setClipToPadding(false);
        content=column(); padding(content,20,0); scroll.addView(content); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if (page.equals("settings")) settings(); else if (page.equals("setup")) setup(); else home();
        if (!page.equals("setup")) navigation();
    }
    private void home() {
        addGap(content,28);
        ImageView logo=new ImageView(this); logo.setImageResource(com.deerlink.app.R.drawable.ic_deer);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(78),dp(78)); lp.gravity=Gravity.CENTER; content.addView(logo,lp);
        TextView title=label("DeerLink",27,text,true); title.setGravity(Gravity.CENTER); content.addView(title);
        TextView sub=label("Auto Disconnect for Your Headset",13,secondary,false); sub.setGravity(Gravity.CENTER); content.addView(sub);
        addGap(content,27);
        boolean enabled=prefs().getBoolean("enabled",false);
        int state=enabled?prefs().getInt("phase",Core.OFF):Core.OFF;
        String name=prefs().getString("device","");
        String status,detail,icon;
        switch (state) {
            case Core.PLAYING: status="Audio Active"; detail="Audio playback detected"; icon="♫"; break;
            case Core.IDLE: status="Idle Detected"; detail="No active audio playback"; icon="Ⅱ"; break;
            case Core.WAITING: status="Waiting for Confirmation"; detail="Check your notifications"; icon="♧"; break;
            case Core.GRACE: status="Grace Period"; detail="We'll check again in a minute"; icon="◷"; break;
            case Core.MANUAL: status="Manual disconnect needed"; detail="Open Bluetooth settings to disconnect"; icon="!"; break;
            case Core.DISCONNECTED: status="No headset connected"; detail="Connect a Bluetooth audio device"; icon="ᛒ"; break;
            default: status=enabled?"Starting monitoring":"Monitoring is off"; detail=enabled?"Checking your devices…":"Turn on monitoring to get started"; icon="◉";
        }
        LinearLayout banner=row(); padding(banner,17,18); banner.setBackground(shape(state==Core.WAITING||state==Core.MANUAL?0xfffff4cc:tint,14));
        TextView symbol=label(icon,28,GREEN,true); symbol.setGravity(Gravity.CENTER); banner.addView(symbol,new LinearLayout.LayoutParams(dp(42),-2));
        LinearLayout bannerText=column(); bannerText.addView(label(status,16,(state==Core.WAITING||state==Core.MANUAL)?0xff171a14:text,true));
        TextView d=label(detail,13,(state==Core.WAITING||state==Core.MANUAL)?0xff46483f:secondary,false); bannerText.addView(d); banner.addView(bannerText); content.addView(banner);
        addGap(content,14);
        item("ᛒ",name.isEmpty()?"Bluetooth headset":name,name.isEmpty()?"Not connected":"Connected",()->openBluetooth());
        String timer="—";
        long since=prefs().getLong("since",0), now=SystemClock.elapsedRealtime();
        if (state==Core.IDLE || state==Core.GRACE) {
            long duration=state==Core.IDLE?prefs().getInt("timeout",20)*60000L:60000L;
            long seconds=Math.max(0,(duration-(now-since)+999)/1000);
            timer=String.format(Locale.getDefault(),"%02d:%02d left",seconds/60,seconds%60);
        } else if (state==Core.WAITING) timer="Awaiting response…";
        else if (state==Core.MANUAL) timer="Disconnect in Bluetooth settings";
        item("◷","Idle Timer",timer,()->{page="settings";render();});
        addGap(content,20);
        LinearLayout monitor=row(); padding(monitor,16,10); monitor.setBackground(shape(GREEN,12));
        TextView mon=label("Monitoring",16,Color.WHITE,true); monitor.addView(mon,new LinearLayout.LayoutParams(0,dp(32),1));
        Switch toggle=new Switch(this); toggle.setContentDescription("Monitoring"); toggle.setChecked(enabled); toggle.setOnCheckedChangeListener((b,on)->toggleMonitoring(on)); monitor.addView(toggle); content.addView(monitor);
        addGap(content,20);
        if (state==Core.MANUAL) button("Open Bluetooth settings",this::openBluetooth);
        if (!bluetoothGranted() || !notificationsGranted()) {
            TextView setupLink=label("Finish permission setup  →",14,GREEN,true); setupLink.setGravity(Gravity.CENTER); padding(setupLink,0,12); setupLink.setOnClickListener(v->{page="setup";render();}); content.addView(setupLink);
        }
    }
    private void refreshTimer() {
        if (timerValue==null) return;
        int state=prefs().getInt("phase",Core.OFF);
        if (state==Core.IDLE || state==Core.GRACE) {
            long duration=state==Core.IDLE?prefs().getInt("timeout",20)*60000L:60000L;
            long seconds=Math.max(0,(duration-(SystemClock.elapsedRealtime()-prefs().getLong("since",0))+999)/1000);
            timerValue.setText(String.format(Locale.getDefault(),"%02d:%02d left",seconds/60,seconds%60));
        }
    }
    private void navigation() {
        LinearLayout nav=row(); nav.setBackgroundColor(surface); padding(nav,0,9);
        TextView home=label("⌂\nHome",13,page.equals("home")?GREEN:secondary,page.equals("home")); home.setGravity(Gravity.CENTER); home.setOnClickListener(v->{page="home";render();});
        TextView settings=label("⚙\nSettings",13,page.equals("settings")?GREEN:secondary,page.equals("settings")); settings.setGravity(Gravity.CENTER); settings.setOnClickListener(v->{page="settings";render();});
        nav.addView(home,new LinearLayout.LayoutParams(0,dp(46),1)); nav.addView(settings,new LinearLayout.LayoutParams(0,dp(46),1)); root.addView(nav);
    }
    private void header(String title) { TextView h=label("‹    "+title,20,text,true); padding(h,0,18); h.setOnClickListener(v->{page="home";render();}); content.addView(h); }
    private void section(String title) { TextView h=label(title,13,text,true); padding(h,0,14); content.addView(h); }
    private void item(String icon,String title,String subtitle,Runnable click) {
        LinearLayout r=row(); r.setBackground(shape(surface,10)); padding(r,13,12);
        TextView i=label(icon,23,GREEN,true); i.setGravity(Gravity.CENTER); r.addView(i,new LinearLayout.LayoutParams(dp(40),-2));
        LinearLayout words=column(); words.addView(label(title,15,text,true)); if (subtitle!=null) { TextView sub=label(subtitle,13,secondary,false); words.addView(sub); if (title.equals("Idle Timer")) timerValue=sub; } r.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=label("›",25,secondary,false); r.addView(arrow); r.setOnClickListener(v->click.run()); content.addView(r);
        View divider=new View(this); divider.setBackgroundColor(line); content.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void settings() {
        header("Settings"); section("Monitoring");
        item("ᛒ","Enable Monitoring",prefs().getBoolean("enabled",false)?"On · monitoring headset activity":"Off",()->toggleMonitoring(!prefs().getBoolean("enabled",false)));
        item("◷","Idle Timeout",prefs().getInt("timeout",20)+" minutes",()->{
            String[] options={"1 minute (testing)","5 minutes", "10 minutes", "20 minutes", "30 minutes", "60 minutes"}; int[] values={1,5,10,20,30,60};
            new AlertDialog.Builder(this).setTitle("Idle timeout").setItems(options,(dialog,which)->{prefs().edit().putInt("timeout",values[which]).apply(); if(prefs().getBoolean("enabled",false)) startService(new Intent(this,MonitorService.class).setAction(MonitorService.TICK)); render();}).show();
        });
        item("⌛","Grace Period","1 minute",()->new AlertDialog.Builder(this).setMessage("After you confirm you're still here, DeerLink waits one minute before starting a fresh idle timer.").setPositiveButton("OK",null).show());
        section("App & Device");
        item("♧","Notifications",notificationsGranted()?"Allowed":"Needs attention",this::openNotifications);
        PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
        item("▣","Battery Optimization",pm.isIgnoringBatteryOptimizations(getPackageName())?"Unrestricted":"System managed",()->openIntent(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        item("ⓘ","Background Guide","Setup for Xiaomi / HyperOS",()->new AlertDialog.Builder(this).setTitle("Background monitoring").setMessage("For more reliable monitoring on HyperOS, open app info and consider setting Battery saver to No restrictions and enabling Autostart if available. Keep the monitoring notification enabled. Names vary by device and version; the system can still stop the service.").setPositiveButton("Open app info",(d,w)->appInfo()).setNegativeButton("Not now",null).show());
        item("ⓘ","Permission setup","Bluetooth and notifications",()->{page="setup";render();});
        item("ⓘ","About DeerLink","Private, offline headset monitoring",()->new AlertDialog.Builder(this).setTitle("About DeerLink").setMessage("DeerLink runs locally without an account, analytics or microphone access. Android does not offer ordinary apps a supported way to disconnect arbitrary headsets; use Bluetooth settings when prompted. Playback routing cannot be reliably attributed to other apps.").setPositiveButton("OK",null).show());
        addGap(content,20);
    }
    private void setup() {
        header("Setup"); addGap(content,8);
        LinearLayout card=column(); card.setBackground(shape(tint,14)); padding(card,20,22);
        TextView shield=label("◇",38,GREEN,true); shield.setGravity(Gravity.CENTER); card.addView(shield);
        TextView t=label("Allow Required Permissions",16,text,true); t.setGravity(Gravity.CENTER); card.addView(t);
        TextView description=label("DeerLink needs a few permissions to monitor your headset and show reminders.",13,secondary,false); description.setGravity(Gravity.CENTER); card.addView(description); content.addView(card); addGap(content,15);
        item("ᛒ","Bluetooth",bluetoothGranted()?"Allowed":"Detect connected audio devices",this::requestNeeded);
        item("♧","Notifications",notificationsGranted()?"Allowed":"Show monitoring and idle reminders",()->{ if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) requestNeeded(); else openNotifications(); });
        item("▣","Background","Foreground service; battery settings are optional",()->openIntent(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        addGap(content,28); button(bluetoothGranted()&&notificationsGranted()?"All Set":"Allow permissions",()->{if(bluetoothGranted()&&notificationsGranted()){page="home";render();}else requestNeeded();});
    }
    private void button(String title,Runnable action) { TextView b=label(title,15,Color.WHITE,true); b.setGravity(Gravity.CENTER); b.setBackground(shape(GREEN,10)); padding(b,12,14); b.setOnClickListener(v->action.run()); content.addView(b,new LinearLayout.LayoutParams(-1,-2)); }
    private boolean bluetoothGranted() { return Build.VERSION.SDK_INT<31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED; }
    private boolean notificationsGranted() {
        NotificationManager nm=getSystemService(NotificationManager.class);
        if ((Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) || !nm.areNotificationsEnabled()) return false;
        NotificationChannel monitor=nm.getNotificationChannel(MonitorService.MONITOR_CHANNEL), alerts=nm.getNotificationChannel(MonitorService.ALERT_CHANNEL);
        return (monitor==null || monitor.getImportance()!=NotificationManager.IMPORTANCE_NONE) && (alerts==null || alerts.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    private void requestNeeded() {
        ArrayList<String> permissions=new ArrayList<>();
        if(Build.VERSION.SDK_INT>=31&&!bluetoothGranted()) permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        if(!permissions.isEmpty()) requestPermissions(permissions.toArray(new String[0]),42); else if(!notificationsGranted()) openNotifications(); else render();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) { super.onRequestPermissionsResult(request,permissions,grants); render(); }
    private void toggleMonitoring(boolean on) {
        if (!on) { prefs().edit().putBoolean("enabled",false).putInt("phase",Core.OFF).apply(); startService(new Intent(this,MonitorService.class).setAction(MonitorService.STOP)); render(); return; }
        if(!MonitorPolicy.canStart(bluetoothGranted(),notificationsGranted())) { page="setup"; render(); return; }
        prefs().edit().putBoolean("enabled",true).apply();
        try { startForegroundService(new Intent(this,MonitorService.class)); } catch (RuntimeException ex) { prefs().edit().putBoolean("enabled",false).apply(); new AlertDialog.Builder(this).setMessage("Couldn't start background monitoring: "+ex.getMessage()).setPositiveButton("OK",null).show(); }
        render();
    }
    private void openIntent(Intent intent) { try { startActivity(intent); } catch (ActivityNotFoundException ex) { Toast.makeText(this,"Settings screen unavailable",Toast.LENGTH_LONG).show(); } }
    private void openBluetooth() { openIntent(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); }
    private void openNotifications() { Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS); i.putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()); openIntent(i); }
    private void appInfo() { openIntent(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))); }
    @Override public void onBackPressed() { if(!page.equals("home")){page="home";render();}else super.onBackPressed(); }
}
