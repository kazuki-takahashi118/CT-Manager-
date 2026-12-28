package com.ctmanager

import android.app.Activity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Extra file tools implemented with Android's Storage Access Framework. */
class AdvancedToolsActivity : Activity() {
    private val openText = 5101
    private val openZip = 5102
    private val chooseExtractFolder = 5103
    private val chooseZipSource = 5104
    private val chooseZipDestination = 5105
    private val openApk = 5106
    private val openHex = 5107
    private var zipSource: Uri? = null
    private var zipName = "archive.zip"
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 16, 18, 18)
            setBackgroundColor(getColor(R.color.vnz_background))
        }
        val title = TextView(this).apply {
            text = "VNZ Advanced Tools"
            textSize = 22f
            setTextColor(getColor(R.color.vnz_on_surface))
            setPadding(0, 4, 0, 14)
        }
        status = TextView(this).apply {
            text = "Choose a tool. Files are accessed through Android's document picker."
            textSize = 12f
            setTextColor(getColor(R.color.vnz_primary))
            setPadding(0, 0, 0, 14)
        }
        root.addView(title)
        root.addView(status)
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addTool(list, "Text editor", "Open and save TXT, JSON, XML, MD and other text files") {
            pick(openText, "*/*")
        }
        addTool(list, "APK inspector", "Read package name, version, SDK and application label") {
            pick(openApk, "application/vnd.android.package-archive")
        }
        addTool(list, "Hex viewer", "View the first 4 KB of a file as hexadecimal bytes") {
            pick(openHex, "*/*")
        }
        addTool(list, "Extract ZIP", "Safely extract a ZIP archive into a folder you choose") {
            pick(openZip, "application/zip")
        }
        addTool(list, "Create ZIP", "Choose a folder, then choose where to save the ZIP archive") {
            pickFolder(chooseZipSource)
        }
        root.addView(MaterialButton(this).apply {
            text = "Back"
            isAllCaps = false
            setOnClickListener { finish() }
        })
        setContentView(root)
    }

    private fun addTool(parent: LinearLayout, name: String, description: String, action: () -> Unit) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 14, 14, 14)
            setBackgroundColor(getColor(R.color.vnz_surface_container))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
        item.addView(TextView(this).apply {
            text = name; textSize = 16f; setTextColor(getColor(R.color.vnz_on_surface))
        })
        item.addView(TextView(this).apply {
            text = description; textSize = 11f; setTextColor(getColor(R.color.vnz_on_surface_variant))
            setPadding(0, 5, 0, 0)
        })
        val card = MaterialCardView(this).apply {
            radius = 16f * resources.displayMetrics.density
            cardElevation = 0f
            setCardBackgroundColor(getColor(R.color.vnz_surface_container))
            strokeWidth = 0
            addView(item)
        }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 })
    }

    private fun pick(request: Int, mime: String) {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }, request)
    }

    private fun pickFolder(request: Int) {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }, request)
    }

    private fun createZipDestination() {
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, "archive.zip")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }, chooseZipDestination)
    }

    @Deprecated("Deprecated by Android, retained for broad API compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri,
                data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
        } catch (_: Exception) {}
        when (requestCode) {
            openText -> editText(uri)
            openApk -> inspectApk(uri)
            openHex -> showHex(uri)
            openZip -> {
                zipSource = uri
                zipName = DocumentFile.fromSingleUri(this, uri)?.name ?: "archive.zip"
                pickFolder(chooseExtractFolder)
            }
            chooseExtractFolder -> extractZip(zipSource ?: return, uri)
            chooseZipSource -> {
                zipSource = uri
                createZipDestination()
            }
            chooseZipDestination -> createZip(zipSource ?: return, uri)
        }
    }

    private fun editText(uri: Uri) {
        try {
            val source = contentResolver.openInputStream(uri)?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            } ?: ""
            if (source.length > 2_000_000) {
                toast("File is too large for the built-in editor (2 MB limit).")
                return
            }
            val editor = EditText(this).apply {
                setText(source); gravity = Gravity.TOP; minLines = 14
                setTextColor(getColor(R.color.vnz_on_surface)); setBackgroundColor(getColor(R.color.vnz_surface_container))
                setPadding(14, 14, 14, 14)
            }
            MaterialAlertDialogBuilder(this).setTitle("Text editor").setView(editor)
                .setNegativeButton("Close", null)
                .setPositiveButton("Save") { _, _ ->
                    try {
                        contentResolver.openOutputStream(uri, "wt")?.use {
                            it.write(editor.text.toString().toByteArray(Charsets.UTF_8))
                        } ?: throw IllegalStateException("No output stream")
                        status.text = "Saved successfully"
                    } catch (_: Exception) { toast("Unable to save. Check document permissions.") }
                }.show()
        } catch (_: Exception) { toast("Unable to read this file.") }
    }

    private fun inspectApk(uri: Uri) {
        try {
            val cache = java.io.File(cacheDir, "inspect.apk")
            contentResolver.openInputStream(uri)?.use { input -> cache.outputStream().use { input.copyTo(it) } }
                ?: throw IllegalStateException("Cannot read APK")
            @Suppress("DEPRECATION")
            val info = packageManager.getPackageArchiveInfo(cache.absolutePath,
                android.content.pm.PackageManager.GET_ACTIVITIES or android.content.pm.PackageManager.GET_PERMISSIONS)
                ?: throw IllegalArgumentException("Invalid or unsupported APK")
            info.applicationInfo?.sourceDir = cache.absolutePath
            info.applicationInfo?.publicSourceDir = cache.absolutePath
            val label = info.applicationInfo?.loadLabel(packageManager)?.toString() ?: "Unknown"
            val version = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toString() else {
                @Suppress("DEPRECATION") info.versionCode.toString()
            }
            val message = "App: $label\nPackage: ${info.packageName}\nVersion: ${info.versionName ?: "unknown"} ($version)\nMin SDK: ${info.applicationInfo?.minSdkVersion ?: "unknown"}\nTarget SDK: ${info.applicationInfo?.targetSdkVersion ?: "unknown"}\nActivities: ${info.activities?.size ?: 0}\nRequested permissions: ${info.requestedPermissions?.size ?: 0}"
            MaterialAlertDialogBuilder(this).setTitle("APK information").setMessage(message)
                .setPositiveButton("OK", null).show()
        } catch (_: Exception) { toast("Could not inspect this APK.") }
    }

    private fun showHex(uri: Uri) {
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(4096)
                val size = input.read(buffer)
                if (size <= 0) ByteArray(0) else buffer.copyOf(size)
            }
                ?: throw IllegalStateException("Cannot read file")
            val out = StringBuilder()
            var offset = 0
            while (offset < bytes.size) {
                out.append(String.format("%08X  ", offset))
                val end = minOf(offset + 16, bytes.size)
                for (i in offset until offset + 16) {
                    if (i < end) out.append(String.format("%02X ", bytes[i].toInt() and 0xFF)) else out.append("   ")
                }
                out.append(" ")
                for (i in offset until end) {
                    val c = bytes[i].toInt() and 0xFF
                    out.append(if (c in 32..126) c.toChar() else '.')
                }
                out.append('\n')
                offset += 16
            }
            MaterialAlertDialogBuilder(this).setTitle("Hex viewer · first 4 KB")
                .setMessage(out.toString()).setPositiveButton("Close", null).show()
        } catch (_: Exception) { toast("Unable to read this file.") }
    }

    private fun extractZip(source: Uri, folderUri: Uri) {
        Thread {
            val result = try {
                val folder = DocumentFile.fromTreeUri(this, folderUri) ?: error("Invalid destination")
                var count = 0
                ZipInputStream(BufferedInputStream(contentResolver.openInputStream(source) ?: error("Cannot open ZIP"))).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val raw = entry.name.replace('\\', '/')
                        val parts = raw.split('/').filter { it.isNotEmpty() }
                        require(parts.none { it == "." || it == ".." } && !raw.startsWith("/")) {
                            "Unsafe path in ZIP"
                        }
                        if (parts.isNotEmpty()) {
                            var parent = folder
                            for (part in parts.dropLast(1)) {
                                parent = parent.findFile(part) ?: parent.createDirectory(part) ?: error("Cannot create folder")
                            }
                            val name = parts.last()
                            if (entry.isDirectory) {
                                if (parent.findFile(name) == null) parent.createDirectory(name) ?: error("Cannot create folder")
                            } else {
                                require(parent.findFile(name) == null) { "File already exists: $name" }
                                val target = parent.createFile("application/octet-stream", name) ?: error("Cannot create file")
                                contentResolver.openOutputStream(target.uri)?.use { output -> zip.copyTo(output) }
                                    ?: error("Cannot write file")
                                count++
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
                "Extracted $count files"
            } catch (e: Exception) { "Extraction failed: ${e.message ?: "unknown error"}" }
            runOnUiThread { status.text = result; toast(result) }
        }.start()
        status.text = "Extracting ZIP…"
    }

    private fun createZip(folderUri: Uri, outputUri: Uri) {
        Thread {
            val result = try {
                val folder = DocumentFile.fromTreeUri(this, folderUri) ?: error("Invalid source folder")
                ZipOutputStream(BufferedOutputStream(contentResolver.openOutputStream(outputUri, "w") ?: error("Cannot create ZIP"))).use { zip ->
                    fun add(doc: DocumentFile, prefix: String) {
                        val name = prefix + (doc.name ?: "unnamed")
                        if (doc.isDirectory) {
                            zip.putNextEntry(ZipEntry("$name/")); zip.closeEntry()
                            doc.listFiles().forEach { add(it, "$name/") }
                        } else {
                            zip.putNextEntry(ZipEntry(name))
                            contentResolver.openInputStream(doc.uri)?.use { it.copyTo(zip) } ?: error("Cannot read ${doc.name}")
                            zip.closeEntry()
                        }
                    }
                    folder.listFiles().forEach { add(it, "") }
                }
                "ZIP archive created"
            } catch (e: Exception) { "ZIP creation failed: ${e.message ?: "unknown error"}" }
            runOnUiThread { status.text = result; toast(result) }
        }.start()
        status.text = "Creating ZIP…"
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
