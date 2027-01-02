package io.github.youbai742812.tiezhu;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Read the Android status, leave changes to the user in system Settings. */
final class BackgroundGuide {
    private final MainActivity page;
    private AlertDialog dialog;
    private TextView system, termux, tieZhu;

    BackgroundGuide(MainActivity activity) { page=activity; }

    void show() {
        if(!page.live() || dialog!=null)return;
        ScrollView scroll=new ScrollView(page);
        LinearLayout body=page.box(false);
        page.pad(body,21,12);
        scroll.addView(body);
        system=page.add(body,page.txt("",14,Page.BLUE,true),0);
        page.add(body,page.hint("安装和登录都靠 Termux 在后台运行。先看 Termux，再看贴祝。能正常用就不用改。"),9);
        LinearLayout steps=page.add(body,page.box(false),13);
        steps.setBackground(page.round(Page.BG,17));
        page.pad(steps,13,12);
        page.add(steps,page.txt(PowerHints.route(Build.BRAND,Build.MANUFACTURER),14,Page.INK,false),0);
        termux=page.add(steps,page.hint(""),12);
        if(Bridge.installed(page))
            page.add(steps,page.action("打开 Termux 应用信息",()->details(Bridge.TERM)),6);
        tieZhu=page.add(steps,page.hint(""),13);
        page.add(steps,page.minor("打开贴祝应用信息",()->details(page.getPackageName())),6);
        page.add(body,page.btn("系统电池优化列表",Page.WHITE,Page.BLUE,this::batteryList),7);
        page.add(body,page.hint("列表里找不到 Termux？先选「所有应用」。上面显示的是 Android 的设置，厂商的省电策略要单独看。"),5);
        page.add(body,page.hint("设好后打开一次 Termux，再回贴祝。任务还在跑就继续等，已报错再点「重试连接」。放开限制可能增加耗电，之后可在原处恢复。"),10);
        dialog=new AlertDialog.Builder(page).setTitle("后台省电设置").setView(scroll)
            .setPositiveButton("完成",null).create();
        dialog.setOnDismissListener(d->{dialog=null;system=termux=tieZhu=null;});
        dialog.show();
        refresh();
    }

    void dismiss() { if(dialog!=null)dialog.dismiss(); }

    void refresh() {
        if(dialog==null || !dialog.isShowing())return;
        PowerManager pm=page.getSystemService(PowerManager.class);
        String line="锁屏或切到后台就停？";
        try {
            if(pm!=null && pm.isPowerSaveMode())line="手机已开启省电模式";
            if(Build.VERSION.SDK_INT>=28 && page.getSystemService(ActivityManager.class).isBackgroundRestricted())
                line="系统限制了贴祝在后台运行";
        } catch(RuntimeException ignored) { }
        system.setText(line);
        termux.setText(Bridge.installed(page)?"Termux · "+status(pm,Bridge.TERM):"请先安装 Termux，再查看它的电池设置");
        tieZhu.setText("贴祝 · "+status(pm,page.getPackageName()));
    }

    private String status(PowerManager pm, String pkg) {
        try {
            if(pm!=null)return pm.isIgnoringBatteryOptimizations(pkg)?"已忽略系统电池优化":"受系统电池优化管理";
        } catch(RuntimeException ignored) { }
        return "请在系统设置查看";
    }

    private boolean open(Intent target) {
        try { page.startActivity(target);return true; }
        catch(RuntimeException unavailable) { return false; }
    }

    private void details(String pkg) {
        if(!open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+pkg))))
            batteryList();
    }

    private void batteryList() {
        if(!open(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)))
            page.toast("请长按应用图标，打开「应用信息」里的电池设置");
    }
}
