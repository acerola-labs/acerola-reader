#[path = "lib/mode.rs"]
pub(crate) mod mode;

#[path = "lib/relay_settings.rs"]
pub(crate) mod relay_settings;

#[path = "lib/singleton.rs"]
pub(crate) mod singleton;

#[path = "lib/sync_direction.rs"]
pub(crate) mod sync_direction;

pub(crate) mod callbacks;
pub(crate) mod fsutil;
pub(crate) mod protocol;
pub(crate) mod storage;
pub(crate) mod trust_store;

pub mod api;

uniffi::setup_scaffolding!();

#[cfg(target_os = "android")]
mod android_init {
    use jni::objects::{Global, JObject};
    use jni::{jni_sig, jni_str};
    use once_cell::sync::OnceCell;
    use tracing_subscriber::filter::{LevelFilter, Targets};
    use tracing_subscriber::prelude::*;

    static CONTEXT: OnceCell<Global<JObject<'static>>> = OnceCell::new();

    #[allow(non_snake_case)]
    #[no_mangle]
    pub extern "system" fn JNI_OnLoad(
        raw_vm: *mut jni::sys::JavaVM,
        _: *mut std::ffi::c_void,
    ) -> jni::sys::jint {
        // SAFETY: the JVM calls `JNI_OnLoad` with a valid, process-wide `JavaVM` pointer.
        let vm = unsafe { jni::JavaVM::from_raw(raw_vm) };

        let global = vm
            .attach_current_thread(|env| -> jni::errors::Result<_> {
                let context = env
                    .call_static_method(
                        jni_str!("android/app/ActivityThread"),
                        jni_str!("currentApplication"),
                        jni_sig!("()Landroid/app/Application;"),
                        &[],
                    )?
                    .l()?;
                env.new_global_ref(context)
            })
            .expect("Failed to get the application context from the JVM");

        unsafe {
            ndk_context::initialize_android_context(
                vm.get_raw().cast(),
                global.as_obj().as_raw().cast(),
            );
        }

        CONTEXT.set(global).ok();

        tracing_subscriber::registry()
            .with(tracing_android::layer("ACEROLA/P2P").unwrap())
            .with(
                Targets::new()
                    .with_default(LevelFilter::WARN)
                    .with_target("acerola_p2p", LevelFilter::DEBUG)
                    .with_target("acerola", LevelFilter::DEBUG)
                    .with_target("acto", LevelFilter::OFF)
                    .with_target("iroh", LevelFilter::DEBUG) // temporary
                    .with_target("noq_proto", LevelFilter::DEBUG) // temporary
                    .with_target("swarm_discovery", LevelFilter::OFF)
                    .with_target("hickory_proto", LevelFilter::OFF)
                    .with_target("iroh", LevelFilter::ERROR),
            )
            .init();

        jni::sys::JNI_VERSION_1_6
    }
}
