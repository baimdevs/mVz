package com.aegis.scan

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var scanJob: Job? = null

    private lateinit var ivShield: ImageView
    private lateinit var tvStatus: TextView
    private lateinit var tvScanned: TextView
    private lateinit var tvThreats: TextView
    private lateinit var tvDbState: TextView
    private lateinit var tvEmptyState: TextView
    private lateinit var tvRatio: TextView
    private lateinit var rvThreats: RecyclerView
    private lateinit var progressBar: LinearProgressIndicator
    private lateinit var btnScan: MaterialButton
    private lateinit var btnCancel: MaterialButton
    private lateinit var btnUpdateDb: MaterialButton
    private lateinit var chipGroupScope: ChipGroup

    private val threatList = mutableListOf<ThreatItem>()
    private lateinit var adapter: ThreatAdapter

    private val colorAccent = Color.parseColor("#22D3EE")
    private val colorSafe = Color.parseColor("#10B981")
    private val colorDanger = Color.parseColor("#EF4444")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val root = findViewById<View>(R.id.rootContainer)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(20.dp + bars.left, 20.dp + bars.top, 20.dp + bars.right, 20.dp + bars.bottom)
            insets
        }

        ivShield = findViewById(R.id.ivShield)
        tvStatus = findViewById(R.id.tvStatus)
        tvScanned = findViewById(R.id.tvScanned)
        tvThreats = findViewById(R.id.tvThreats)
        tvDbState = findViewById(R.id.tvDbState)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        tvRatio = findViewById(R.id.tvRatio)
        rvThreats = findViewById(R.id.rvThreats)
        progressBar = findViewById(R.id.progressBar)
        btnScan = findViewById(R.id.btnScan)
        btnCancel = findViewById(R.id.btnCancel)
        btnUpdateDb = findViewById(R.id.btnUpdateDb)
        chipGroupScope = findViewById(R.id.chipGroupScope)

        adapter = ThreatAdapter(
            onQuarantine = { item -> confirmQuarantine(item) },
            onDelete = { item -> confirmDelete(item) }
        )
        rvThreats.layoutManager = LinearLayoutManager(this)
        rvThreats.adapter = adapter

        reloadDb()

        btnScan.setOnClickListener {
            animatePress(it)
            if (!hasStorageAccess()) {
                requestStorageAccess()
                return@setOnClickListener
            }
            startScan()
        }

        btnCancel.setOnClickListener {
            scanJob?.cancel()
            btnCancel.visibility = View.GONE
            btnScan.isEnabled = true
            btnScan.text = "Pindai Ulang"
            progressBar.visibility = View.INVISIBLE
            tvRatio.visibility = View.INVISIBLE
            setVisualState(colorAccent, "Pemindaian dibatalkan")
        }

        btnUpdateDb.setOnClickListener {
            updateDatabaseOnline()
        }
    }

    private fun reloadDb() {
        val dbFile = ensureDefaultDb()
        val ok = NativeBridge.loadDb(dbFile.absolutePath)
        if (ok) {
            tvDbState.text = "Aktif"
            tvDbState.setTextColor(colorSafe)
        } else {
            tvDbState.text = "Gagal"
            tvDbState.setTextColor(colorDanger)
            setVisualState(colorDanger, "Database signature gagal dimuat")
        }
    }

    private fun updateDatabaseOnline() {
        btnUpdateDb.isEnabled = false
        setVisualState(colorAccent, "Mengunduh feed hash HTTPS...")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    // Feed hash SHA-256 publik (URLhaus/MalwareBazaar format teks baris-demi-baris)
                    val url = URL("https://bazaar.abuse.ch/export/txt/sha256/recent/")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 12000
                        requestMethod = "GET"
                    }
                    if (conn.responseCode == 200) {
                        val dbFile = File(filesDir, "sig.db")
                        val lines = conn.inputStream.bufferedReader().useLines { seq ->
                            seq.map { it.trim().lowercase() }
                                .filter { it.length == 64 && it.all { c -> c.isDigit() || c in 'a'..'f' } }
                                .take(50000)
                                .toMutableList()
                        }
                        // Pastikan hash uji EICAR tetap ada
                        lines.add("275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f")
                        dbFile.writeText(lines.joinToString("\n"))
                        lines.size
                    } else -1
                } catch (_: Exception) { -1 }
            }
            btnUpdateDb.isEnabled = true
            if (result > 0) {
                reloadDb()
                setVisualState(colorSafe, "DB diperbarui ($result hash)")
            } else {
                setVisualState(colorDanger, "Gagal update DB (cek koneksi)")
            }
        }
    }

    private fun confirmQuarantine(item: ThreatItem) {
        AlertDialog.Builder(this)
            .setTitle("Karantina File?")
            .setMessage("Pindahkan ${item.name} ke ruang karantina privat aplikasi?")
            .setPositiveButton("Karantina") { _, _ ->
                val qDir = File(filesDir, "quarantine").apply { mkdirs() }
                val src = File(item.path)
                val dst = File(qDir, "${System.currentTimeMillis()}_${src.name}.qtn")
                val moved = src.renameTo(dst) || (src.copyTo(dst, overwrite = true).exists() && src.delete())
                if (moved) {
                    removeThreat(item)
                    Toast.makeText(this, "Dipindah ke karantina", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Gagal memindahkan file", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDelete(item: ThreatItem) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Permanen?")
            .setMessage("${item.name} akan dihapus permanen dan tidak bisa dikembalikan.")
            .setPositiveButton("Hapus") { _, _ ->
                if (File(item.path).delete()) {
                    removeThreat(item)
                    Toast.makeText(this, "File dihapus", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Gagal menghapus file", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun removeThreat(item: ThreatItem) {
        threatList.removeAll { it.path == item.path }
        adapter.submitList(threatList.toList())
        tvThreats.text = threatList.size.toString()
        tvEmptyState.visibility = if (threatList.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun selectedScopePath(): String {
        return when (chipGroupScope.checkedChipId) {
            R.id.chipDocuments -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).absolutePath
            R.id.chipAll -> Environment.getExternalStorageDirectory().absolutePath
            else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath
        }
    }

    private fun animEnabled(): Boolean {
        return try {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        } catch (_: Exception) { true }
    }

    private fun animatePress(view: View) {
        if (!animEnabled()) return
        view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
        }.start()
    }

    private fun setVisualState(color: Int, statusText: String) {
        tvStatus.text = statusText
        tvStatus.setTextColor(color)
        ivShield.imageTintList = ColorStateList.valueOf(color)
    }

    private fun ensureDefaultDb(): File {
        val db = File(filesDir, "sig.db")
        if (!db.exists()) {
            db.writeText("275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f\n")
        }
        return db
    }

    private fun hasStorageAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else true
    }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }
    }

    private fun startScan() {
        btnScan.isEnabled = false
        btnScan.text = "Memindai..."
        btnCancel.visibility = View.VISIBLE
        progressBar.visibility = View.VISIBLE
        progressBar.isIndeterminate = true
        tvRatio.visibility = View.INVISIBLE
        threatList.clear()
        adapter.submitList(emptyList())
        tvEmptyState.visibility = View.VISIBLE
        tvScanned.text = "0"
        tvThreats.text = "0"
        val target = selectedScopePath()
        setVisualState(colorAccent, "Mengumpulkan daftar file (C++ NDK)...")

        scanJob = scope.launch {
            var totalFiles = 0
            withContext(Dispatchers.IO) {
                val files = NativeBridge.listFiles(target) ?: emptyArray()
                totalFiles = files.size
                withContext(Dispatchers.Main) {
                    progressBar.isIndeterminate = false
                    progressBar.max = totalFiles.coerceAtLeast(1)
                    tvRatio.visibility = View.VISIBLE
                    tvRatio.text = "0 / $totalFiles"
                }

                for ((idx, path) in files.withIndex()) {
                    ensureActive()
                    if (NativeBridge.scanFile(path)) {
                        val item = ThreatItem(path)
                        runOnUiThread {
                            threatList.add(item)
                            adapter.submitList(threatList.toList())
                            tvThreats.text = threatList.size.toString()
                            tvEmptyState.visibility = View.GONE
                        }
                    }
                    if (idx % 15 == 0 || idx == totalFiles - 1) {
                        val current = idx + 1
                        val name = File(path).name
                        runOnUiThread {
                            progressBar.progress = current
                            tvScanned.text = current.toString()
                            tvRatio.text = "$current / $totalFiles"
                            setVisualState(colorAccent, "Memindai: $name")
                        }
                    }
                }
            }

            btnCancel.visibility = View.GONE
            progressBar.visibility = View.INVISIBLE
            tvRatio.visibility = View.INVISIBLE
            btnScan.isEnabled = true
            btnScan.text = "Pindai Ulang"
            if (threatList.isEmpty()) {
                setVisualState(colorSafe, "Aman — $totalFiles file bersih")
            } else {
                setVisualState(colorDanger, "Terdeteksi ${threatList.size} ancaman!")
            }
        }
    }

    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
