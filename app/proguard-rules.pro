# YORU release（R8）保留规则。
# 原则：只给"靠反射/注解在运行时找类"的库开口子，其余交给 R8 收缩。

# ---------------------------------------------------------------------------
# Gson：历史记录、NAS 账号、设置状态都是反射读写字段，字段名一旦被改就静默丢数据。
# ---------------------------------------------------------------------------
-keep class com.xichen.yoru.model.** { *; }
# Gson 实际读写的两个 data 包类型：播放偏好与 NAS 账号存储用的私有 Dto。
-keep class com.xichen.yoru.data.PlaybackPreference { *; }
-keep class com.xichen.yoru.data.ConnectionStore$Dto { *; }
-keepclassmembers enum com.xichen.yoru.** { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod

# ---------------------------------------------------------------------------
# smbj：SMB2 报文靠 @SMB2Field 注解 + 反射拼装，缺一条就会在读写时抛 NoSuchField。
# ---------------------------------------------------------------------------
-keep class com.hierynomus.** { *; }
-keepattributes RuntimeVisibleAnnotations, RuntimeInvisibleAnnotations
-dontwarn com.hierynomus.**
-dontwarn org.bouncycastle.**
-dontwarn org.spongycastle.**
-dontwarn javax.naming.**

# jcifs-ng 只用于 NetShareEnum 枚举共享，同样是反射密集。
-keep class jcifs.** { *; }
-dontwarn jcifs.**
# BouncyCastle 的 JCA provider 用"字符串类名"注册算法（MessageDigest.MD4 → …$CBC），
# R8 一旦改名或裁掉 org.bouncycastle.jcajce.provider.**，provider 还在但算法查不到，
# 真机表现是枚举共享时 "no such algorithm: MD4 for provider BC"（NTLM Type3 需要 MD4）。
-keep class org.bouncycastle.** { *; }
-keepclassmembers class * extends java.security.Provider {
    public <init>(...);
    *** <fields>;
}
# jcifs-ng 带进来的 mbassy 事件总线引用 Java EE 的 javax.el（Android 上永远不存在），
# 这条路径不会被走到，R8 只需要闭嘴。
-dontwarn javax.el.**
# mbassy 靠反射实例化 handler/dispatch 类（要求带 SubscriptionContext 的构造器），
# 一旦改名或删构造器，共享枚举就会在 release 包里炸掉——真机上实测踩过。
-keep class net.engio.mbassy.** { *; }
-keepclassmembers class * {
    @net.engio.mbassy.listener.Handler <init>(...);
    @net.engio.mbassy.listener.Handler <methods>;
}

# slf4j 绑到 slf4j-nop，缺实现时不要报警。
-dontwarn org.slf4j.**

# ---------------------------------------------------------------------------
# 播放器：FFmpeg 兜底解码器按类名加载 native 桥接，Media3 自带 consumer 规则之外的部分。
# ---------------------------------------------------------------------------
-keep class org.jellyfin.** { *; }
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Coil3 自带 consumer 规则，这里只兜底图片解码器引用。
-dontwarn coil3.**

# ---------------------------------------------------------------------------
# 压缩包漫画（W1）：libarchive 靠 JNI 双向调用——native 侧按类名/方法名回调 Java，
# R8 一旦改名或裁掉成员，7z/RAR5 解码会在真机抛 UnsatisfiedLinkError / NoSuchMethod。
# 坐标 me.zhanghai.android.libarchive:library:1.1.7（取自 Mihon main，已核实）。
# ---------------------------------------------------------------------------
-keep class me.zhanghai.android.libarchive.** { *; }
-dontwarn me.zhanghai.android.libarchive.**

# ---------------------------------------------------------------------------
# 调试信息：崩溃栈里保留行号，配合 mapping 文件定位。
# ---------------------------------------------------------------------------
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
