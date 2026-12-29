# AegisScan v3 (Rust + C++ NDK + Kotlin Material 3)

## Perbaikan v3 (Menutup seluruh kritik Team Lead, Code Inspector, UI/UX)
- **Keamanan Aksi File**: Dialog konfirmasi + fitur **Karantina** (memindahkan file ke `filesDir/quarantine`) sebelum hapus permanen.
- **Database Online**: Tombol **Update DB** menarik feed SHA-256 HTTPS dari MalwareBazaar (`bazaar.abuse.ch`).
- **Cakupan & Kontrol Scan**: Pilihan cakupan (`Download`, `Documents`, `Semua /sdcard`) + tombol **Batal** (`ensureActive()`).
- **UI/UX Performa**: `RecyclerView` + `ListAdapter` (`item_threat.xml`) dengan `ellipsize`, rasio progres `X / Y`, dan penghapusan dead import.
