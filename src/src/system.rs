use jni::{errors::Result, objects::{GlobalRef, JObject, JValue}, sys, JNIEnv, JavaVM};
use std::sync::{atomic::{AtomicUsize, Ordering}, mpsc, Mutex, OnceLock};

static IDS: OnceLock<(usize, usize)> = OnceLock::new();
static OVERLAY: Mutex<Option<GlobalRef>> = Mutex::new(None);
static GEN: AtomicUsize = AtomicUsize::new(0);

pub fn init(vm: usize, activity: usize) { let _ = IDS.set((vm, activity)); }

fn vm() -> JavaVM { unsafe { JavaVM::from_raw(IDS.get().unwrap().0 as *mut sys::JavaVM).unwrap() } }

fn with<T: Default>(f: impl FnOnce(&mut JNIEnv, &JObject) -> Result<T>) -> T {
    let vm = vm();
    let mut env = vm.attach_current_thread().unwrap();
    let act = unsafe { JObject::from_raw(IDS.get().unwrap().1 as sys::jobject) };
    f(&mut env, &act).unwrap_or_else(|_| {
        let _ = env.exception_clear();
        T::default()
    })
}

pub fn is_on() -> bool { OVERLAY.lock().unwrap().is_some() }

pub fn can_overlay() -> bool {
    with(|env, act| env.call_static_method("android/provider/Settings", "canDrawOverlays",
        "(Landroid/content/Context;)Z", &[JValue::Object(act)])?.z())
}

pub fn ask_overlay() {
    with(|env, act| {
        let action = env.new_string("android.settings.action.MANAGE_OVERLAY_PERMISSION")?;
        let text = env.new_string("package:com.screendimmer")?;
        let uri = env.call_static_method("android/net/Uri", "parse",
            "(Ljava/lang/String;)Landroid/net/Uri;", &[JValue::Object(&text)])?.l()?;
        let intent = env.new_object("android/content/Intent", "(Ljava/lang/String;Landroid/net/Uri;)V",
            &[JValue::Object(&action), JValue::Object(&uri)])?;
        env.call_method(act, "startActivity", "(Landroid/content/Intent;)V", &[JValue::Object(&intent)])?;
        Ok(())
    })
}

pub fn ask_notification() {
    with(|env, act| {
        let p = env.new_string("android.permission.POST_NOTIFICATIONS")?;
        let list = env.new_object_array(1, "java/lang/String", &p)?;
        env.call_method(act, "requestPermissions", "([Ljava/lang/String;I)V",
            &[JValue::Object(&list), JValue::Int(1)])?;
        Ok(())
    })
}

pub fn notify(text: &str) {
    with(|env, act| {
        let key = env.new_string("notification")?;
        let nm = env.call_method(act, "getSystemService", "(Ljava/lang/String;)Ljava/lang/Object;",
            &[JValue::Object(&key)])?.l()?;
        let id = env.new_string("dim")?;
        let title = env.new_string("Screen Dimmer")?;
        let body = env.new_string(text)?;
        let channel = env.new_object("android/app/NotificationChannel",
            "(Ljava/lang/String;Ljava/lang/CharSequence;I)V",
            &[JValue::Object(&id), JValue::Object(&title), JValue::Int(2)])?;
        env.call_method(&nm, "createNotificationChannel", "(Landroid/app/NotificationChannel;)V",
            &[JValue::Object(&channel)])?;
        let b = env.new_object("android/app/Notification$Builder",
            "(Landroid/content/Context;Ljava/lang/String;)V", &[JValue::Object(act), JValue::Object(&id)])?;
        env.call_method(&b, "setSmallIcon", "(I)Landroid/app/Notification$Builder;", &[JValue::Int(17301659)])?;
        env.call_method(&b, "setContentTitle", "(Ljava/lang/CharSequence;)Landroid/app/Notification$Builder;",
            &[JValue::Object(&title)])?;
        env.call_method(&b, "setContentText", "(Ljava/lang/CharSequence;)Landroid/app/Notification$Builder;",
            &[JValue::Object(&body)])?;
        let n = env.call_method(&b, "build", "()Landroid/app/Notification;", &[])?.l()?;
        env.call_method(&nm, "notify", "(ILandroid/app/Notification;)V", &[JValue::Int(1), JValue::Object(&n)])?;
        Ok(())
    })
}

fn quit(looper: Option<GlobalRef>) {
    if let Some(l) = looper {
        with(|env, _| {
            env.call_method(l.as_obj(), "quitSafely", "()V", &[])?;
            Ok(())
        });
    }
}

pub fn hide() {
    GEN.fetch_add(1, Ordering::SeqCst);
    quit(OVERLAY.lock().unwrap().take());
}

// Setiap overlay punya thread dan Looper sendiri, jadi tidak perlu kelas Java.
pub fn show(level: u32, warm: bool, minutes: u64) {
    let gen = GEN.fetch_add(1, Ordering::SeqCst) + 1;
    let (tx, rx) = mpsc::channel();
    std::thread::spawn(move || {
        with(|env, act| {
            env.call_static_method("android/os/Looper", "prepare", "()V", &[])?;
            let app = env.call_method(act, "getApplicationContext", "()Landroid/content/Context;", &[])?.l()?;
            let key = env.new_string("window")?;
            let wm = env.call_method(&app, "getSystemService", "(Ljava/lang/String;)Ljava/lang/Object;",
                &[JValue::Object(&key)])?.l()?;
            let view = env.new_object("android/view/View", "(Landroid/content/Context;)V", &[JValue::Object(&app)])?;

            let dim = (100 - level.min(100)) as f32 / 90.0;
            let tint = if warm { 0.18 } else { 0.0 };
            let a = 1.0 - (1.0 - dim) * (1.0 - tint);
            let k = if a > 0.0 { tint / a } else { 0.0 };
            let color = (((a * 255.0) as u32) << 24) | (((255.0 * k) as u32) << 16) | (((140.0 * k) as u32) << 8);
            env.call_method(&view, "setBackgroundColor", "(I)V", &[JValue::Int(color as i32)])?;

            // flags: tidak bisa fokus/disentuh, menutupi seluruh layar
            let lp = env.new_object("android/view/WindowManager$LayoutParams", "(IIIII)V",
                &[JValue::Int(-1), JValue::Int(-1), JValue::Int(2038), JValue::Int(8 | 16 | 256 | 512), JValue::Int(-3)])?;
            env.set_field(&lp, "alpha", "F", JValue::Float(0.8))?;
            if level == 100 {
                env.set_field(&lp, "screenBrightness", "F", JValue::Float(1.0))?;
            }
            env.call_method(&wm, "addView", "(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V",
                &[JValue::Object(&view), JValue::Object(&lp)])?;

            let looper = env.call_static_method("android/os/Looper", "myLooper", "()Landroid/os/Looper;", &[])?.l()?;
            let _ = tx.send(env.new_global_ref(&looper)?);
            env.call_static_method("android/os/Looper", "loop", "()V", &[])?;
            env.call_method(&wm, "removeViewImmediate", "(Landroid/view/View;)V", &[JValue::Object(&view)])?;
            Ok(())
        })
    });
    if let Ok(new) = rx.recv() {
        let old = OVERLAY.lock().unwrap().replace(new);
        quit(old);
    }
    if minutes > 0 {
        std::thread::spawn(move || {
            std::thread::sleep(std::time::Duration::from_secs(minutes * 60));
            if GEN.load(Ordering::SeqCst) == gen { hide(); }
        });
    }
}
