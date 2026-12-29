use jni::objects::{JClass, JString};
use jni::sys::jboolean;
use jni::JNIEnv;
use sha2::{Digest, Sha256};
use std::collections::HashSet;
use std::fs::File;
use std::io::{BufRead, BufReader, Read};
use std::panic::catch_unwind;
use std::sync::RwLock;

static DB: RwLock<Option<HashSet<String>>> = RwLock::new(None);

fn load_db_inner(path: &str) -> Result<usize, String> {
    let f = File::open(path).map_err(|e| e.to_string())?;
    let mut set = HashSet::new();
    for line in BufReader::new(f).lines().map_while(Result::ok) {
        let h = line.trim().to_ascii_lowercase();
        if h.len() == 64 && h.chars().all(|c| c.is_ascii_hexdigit()) {
            set.insert(h);
        }
    }
    let count = set.len();
    *DB.write().map_err(|_| "lock poisoned")? = Some(set);
    Ok(count)
}

fn scan_file_inner(path: &str) -> Result<bool, String> {
    let mut f = File::open(path).map_err(|e| e.to_string())?;
    let mut hasher = Sha256::new();
    let mut buf = [0u8; 64 * 1024];
    loop {
        let n = f.read(&mut buf).map_err(|e| e.to_string())?;
        if n == 0 { break; }
        hasher.update(&buf[..n]);
    }
    let digest = hex::encode(hasher.finalize());
    let hit = DB.read().ok()
        .and_then(|g| g.as_ref().map(|s| s.contains(&digest)))
        .unwrap_or(false);
    Ok(hit)
}

#[no_mangle]
pub extern "system" fn Java_com_aegis_scan_NativeBridge_loadDb(
    mut env: JNIEnv, _class: JClass, db_path: JString,
) -> jboolean {
    let ok = catch_unwind(|| {
        let p: String = env.get_string(&db_path).ok()?.into();
        load_db_inner(&p).ok().map(|_| true)
    }).ok().flatten().unwrap_or(false);
    if ok { 1 } else { 0 }
}

#[no_mangle]
pub extern "system" fn Java_com_aegis_scan_NativeBridge_scanFile(
    mut env: JNIEnv, _class: JClass, file_path: JString,
) -> jboolean {
    let hit = catch_unwind(|| {
        let p: String = env.get_string(&file_path).ok()?.into();
        scan_file_inner(&p).ok()
    }).ok().flatten().unwrap_or(false);
    if hit { 1 } else { 0 }
}
