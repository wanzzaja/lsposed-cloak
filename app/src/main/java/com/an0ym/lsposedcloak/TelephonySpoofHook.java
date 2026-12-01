package com.an0ym.lsposedcloak;

import android.telephony.CellIdentityLte;
import android.telephony.CellInfo;
import android.telephony.CellInfoLte;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class TelephonySpoofHook {
    private static final Random RNG = new Random();
    private static final int FAKE_LAC = 1234;
    private static final int FAKE_CID = 50000 + RNG.nextInt(5000);
    
    // Variabel penampung IMEI
    private static String SYNCED_IMEI = null;
    private static String SYNCED_MEID = null;

    public static void install(XC_LoadPackage.LoadPackageParam lp) {
        try {
            // Sinkronisasi IMEI dari Script ZIUZ
            SYNCED_IMEI = getProp("persist.radio.imei");
            SYNCED_MEID = getProp("persist.radio.meid");

            // Fallback kalau script ZIUZ belum jalan
            if (SYNCED_IMEI == null || SYNCED_IMEI.isEmpty() || SYNCED_IMEI.equals("unknown")) {
                SYNCED_IMEI = "35" + (100000000000L + RNG.nextInt(900000000));
            }
            if (SYNCED_MEID == null || SYNCED_MEID.isEmpty() || SYNCED_MEID.equals("unknown")) {
                SYNCED_MEID = "A10000" + String.format("%08d", RNG.nextInt(99999999));
            }

            hookTelephonyManager(lp);
            hookPhoneSubInfoProxy(lp);
            hookPhoneSubInfoController(lp);
            
            Logger.i("TelephonySpoofHook installed. IMEI: " + SYNCED_IMEI);
        } catch (Throwable t) { Logger.e("TelephonySpoofHook", t); }
    }

    // Fungsi Pembaca Property
    private static String getProp(String key) {
        try {
            Class<?> propClass = Class.forName("android.os.SystemProperties");
            return (String) XposedHelpers.callStaticMethod(propClass, "get", key);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void hookTelephonyManager(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> tmClass = XposedHelpers.findClass("android.telephony.TelephonyManager", lp.classLoader);
            
            XposedBridge.hookAllMethods(tmClass, "getImei", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(tmClass, "getDeviceId", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(tmClass, "getMeid", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_MEID); }
            });
            
            XposedBridge.hookAllMethods(tmClass, "getAllCellInfo", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getResult() == null) return;
                    List<CellInfo> infos = (List<CellInfo>) param.getResult();
                    List<CellInfo> spoofed = new ArrayList<>();
                    for (CellInfo info : infos) {
                        if (info instanceof CellInfoLte) spoofed.add(spoofLte((CellInfoLte) info));
                    }
                    if (!spoofed.isEmpty()) param.setResult(spoofed);
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void hookPhoneSubInfoProxy(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> subInfoClass = XposedHelpers.findClass("com.android.internal.telephony.IPhoneSubInfo$Stub$Proxy", lp.classLoader);
            
            XposedBridge.hookAllMethods(subInfoClass, "getDeviceId", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(subInfoClass, "getImeiForSubscriber", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(subInfoClass, "getDeviceIdForSubscriber", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(subInfoClass, "getMeidForSubscriber", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_MEID); }
            });
        } catch (Throwable ignored) {}
    }

    private static void hookPhoneSubInfoController(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> controllerClass = XposedHelpers.findClass("com.android.internal.telephony.PhoneSubInfoController", lp.classLoader);
            
            XposedBridge.hookAllMethods(controllerClass, "getImeiForSubscriber", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(controllerClass, "getDeviceIdForSubscriber", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(controllerClass, "getDeviceId", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_IMEI); }
            });
            XposedBridge.hookAllMethods(controllerClass, "getMeidForSubscriber", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) { param.setResult(SYNCED_MEID); }
            });
        } catch (Throwable ignored) {}
    }

    private static CellInfoLte spoofLte(CellInfoLte info) {
        try {
            Field identityField = CellInfoLte.class.getDeclaredField("mCellIdentityLte");
            identityField.setAccessible(true);
            Class<?>[] paramTypes = {int.class, int.class, int.class, int.class, int.class, String.class, String.class, int.class};
            Object[] params = {FAKE_CID, 0, 0, FAKE_LAC, 0, "510", "10", 0}; 
            java.lang.reflect.Constructor<CellIdentityLte> ctor = CellIdentityLte.class.getConstructor(paramTypes);
            CellIdentityLte fakeIdentity = ctor.newInstance(params);
            Field newField = CellInfoLte.class.getDeclaredField("mCellIdentityLte");
            newField.setAccessible(true);
            newField.set(info, fakeIdentity);
            return info;
        } catch (Throwable t) { return info; }
    }
}
