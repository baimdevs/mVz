#include <jni.h>
#include <dirent.h>
#include <sys/stat.h>
#include <string>
#include <vector>

static void walkDir(const std::string& dir, std::vector<std::string>& out, int depth) {
    if (depth > 8 || out.size() >= 20000) return;
    DIR* d = opendir(dir.c_str());
    if (!d) return;
    struct dirent* ent;
    while ((ent = readdir(d)) != nullptr) {
        std::string name = ent->d_name;
        if (name == "." || name == "..") continue;
        std::string full = dir + "/" + name;
        struct stat st{};
        if (lstat(full.c_str(), &st) != 0 || S_ISLNK(st.st_mode)) continue;
        if (S_ISDIR(st.st_mode)) {
            walkDir(full, out, depth + 1);
        } else if (S_ISREG(st.st_mode) && st.st_size > 0 && st.st_size <= 150L * 1024 * 1024) {
            out.push_back(std::move(full));
        }
    }
    closedir(d);
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_aegis_scan_NativeBridge_listFiles(JNIEnv* env, jclass, jstring jRoot) {
    const char* root = env->GetStringUTFChars(jRoot, nullptr);
    if (!root) return nullptr;
    std::vector<std::string> files;
    walkDir(root, files, 0);
    env->ReleaseStringUTFChars(jRoot, root);

    jclass strCls = env->FindClass("java/lang/String");
    if (!strCls) return nullptr;
    jobjectArray arr = env->NewObjectArray(static_cast<jsize>(files.size()), strCls, nullptr);
    if (!arr) return nullptr;
    for (size_t i = 0; i < files.size(); ++i) {
        jstring s = env->NewStringUTF(files[i].c_str());
        if (!s) continue;
        env->SetObjectArrayElement(arr, static_cast<jsize>(i), s);
        env->DeleteLocalRef(s);
    }
    return arr;
}
