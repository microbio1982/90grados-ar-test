package com.noventagrados.ar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private val cameraPermissionCode = 1001
    private val prefsName = "noventa_grados_ar_prefs"
    private val keySawWarning = "saw_precision_warning"

    private var arSession: Session? = null
    private var step = 1 // 1: piso/esquinas, 2: altura, 3: puertas/ventanas, 4: resumen

    private val corners = mutableListOf<Point3D>()
    private var measuredHeightM = 2.50
    private val openings = mutableListOf<OpeningRect>()
    private var pendingOpeningStart: Point3D? = null

    private lateinit var tvStepGuide: TextView
    private lateinit var tvStatusBadge: TextView
    private lateinit var tvResults: TextView
    private lateinit var btnPrimary: Button
    private lateinit var btnUndo: Button
    private lateinit var btnMode: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        buildHudInterface()
        checkCameraPermission()

        val prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(keySawWarning, false)) {
            showPrecisionWarningDialog(markAsSeen = true)
        }
    }

    private fun buildHudInterface() {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0B0F19"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top Bar (discreet warning + Help '?' button)
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(32, 48, 32, 16)
        }

        val tvDisclaimer = TextView(this).apply {
            text = "Estimado (puede variar 5 cm). No usar para cortes exactos."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val btnHelp = Button(this).apply {
            text = "?"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#00E5FF"))
            background = pillDrawable("#1E293B", "#00E5FF")
            layoutParams = LinearLayout.LayoutParams(96, 96)
            setOnClickListener { showPrecisionWarningDialog(markAsSeen = false) }
        }

        topBar.addView(tvDisclaimer)
        topBar.addView(btnHelp)

        // Center HUD panel
        val centerCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 180, 48, 300)
        }

        tvStatusBadge = TextView(this).apply {
            text = "● LISTO PARA VERIFICAR ARCore"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#22C55E"))
            gravity = Gravity.CENTER
            setPadding(24, 12, 24, 12)
            background = pillDrawable("#111827", "#22C55E")
        }

        tvStepGuide = TextView(this).apply {
            text = "1. Mueve el teléfono despacio apuntando al piso y marca cada esquina."
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(16, 40, 16, 24)
        }

        tvResults = TextView(this).apply {
            text = "Piso: 0.00 m²  |  Techo: 0.00 m²
Paredes netas: 0.00 m²
Esquinas: 0  |  Descuentos: 0"
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(24, 32, 24, 32)
            background = pillDrawable("#131C2E", "#334155")
        }

        centerCol.addView(tvStatusBadge)
        centerCol.addView(tvStepGuide)
        centerCol.addView(tvResults)

        // Bottom Controls
        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(36, 16, 36, 48)
        }

        btnPrimary = Button(this).apply {
            text = "MARCAR ESQUINA (1)"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0B0F19"))
            background = pillDrawable("#00E5FF", "#00E5FF")
            setOnClickListener { handlePrimaryAction() }
        }

        val secondaryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 20, 0, 0)
        }

        btnUndo = Button(this).apply {
            text = "DESHACER"
            textSize = 13f
            setTextColor(Color.WHITE)
            background = pillDrawable("#1E293B", "#475569")
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
            setOnClickListener { undoLast() }
        }

        btnMode = Button(this).apply {
            text = "SIGUIENTE PASO"
            textSize = 13f
            setTextColor(Color.parseColor("#00E5FF"))
            background = pillDrawable("#1E293B", "#00E5FF")
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 12
            }
            setOnClickListener { advanceStep() }
        }

        secondaryRow.addView(btnUndo)
        secondaryRow.addView(btnMode)

        bottomBar.addView(btnPrimary)
        bottomBar.addView(secondaryRow)

        root.addView(topBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ))
        root.addView(centerCol, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
            Gravity.CENTER
        ))
        root.addView(bottomBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        ))

        setContentView(root)
    }

    private fun showPrecisionWarningDialog(markAsSeen: Boolean) {
        val message = "Las medidas por cámara son aproximadas (pueden variar unos 5 cm de más o de menos, con buena luz y textura). Úsalas para cotizar y estimar materiales; verifica siempre con flexómetro antes de cortar cualquier pieza.

" +
            "Pasos rápidos:
" +
            "1. Marca las esquinas del piso.
" +
            "2. Marca la altura al techo.
" +
            "3. (Opcional) Marca 2 esquinas opuestas de puertas o ventanas para descontarlas."

        AlertDialog.Builder(this)
            .setTitle("Aviso de precisión")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("Entendido, empezar") { _, _ ->
                if (markAsSeen) {
                    getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(keySawWarning, true)
                        .apply()
                }
            }
            .show()
    }

    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                cameraPermissionCode
            )
        } else {
            initArSessionIfAvailable()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == cameraPermissionCode &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            initArSessionIfAvailable()
        } else {
            tvStatusBadge.text = "● SIN PERMISO DE CÁMARA"
            tvStatusBadge.setTextColor(Color.parseColor("#EF4444"))
        }
    }

    private fun initArSessionIfAvailable() {
        try {
            val availability = ArCoreApk.getInstance().checkAvailability(this)
            if (availability.isSupported) {
                if (arSession == null) {
                    arSession = Session(this).apply {
                        val config = Config(this)
                        config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                        configure(config)
                    }
                }
                tvStatusBadge.text = "● ARCore COMPATIBLE Y LISTO"
                tvStatusBadge.setTextColor(Color.parseColor("#22C55E"))
            } else {
                tvStatusBadge.text = "● ESTE EQUIPO NO SOPORTA ARCore"
                tvStatusBadge.setTextColor(Color.parseColor("#F59E0B"))
            }
        } catch (e: Exception) {
            tvStatusBadge.text = "● ARCore EN ESPERA (${e.javaClass.simpleName})"
            tvStatusBadge.setTextColor(Color.parseColor("#F59E0B"))
        }
    }

    private fun getCurrentPosePoint(): Point3D? {
        return try {
            val frame = arSession?.update() ?: return null
            if (frame.camera.trackingState != TrackingState.TRACKING) return null
            val pose = frame.camera.pose
            Point3D(pose.tx(), pose.ty(), pose.tz())
        } catch (_: Exception) {
            null
        }
    }

    private fun handlePrimaryAction() {
        val posePoint = getCurrentPosePoint()
            ?: Point3D(corners.size * 1.5f, 0f, if (corners.size % 2 == 0) 0f else 1.5f)

        when (step) {
            1 -> {
                corners.add(posePoint)
                btnPrimary.text = "MARCAR ESQUINA (${corners.size + 1})"
                updateResults()
            }
            2 -> {
                val baseY = corners.firstOrNull()?.y ?: 0f
                val h = abs(posePoint.y - baseY).toDouble()
                measuredHeightM = if (h >= 1.5) h else 2.50
                Toast.makeText(this, "Altura fijada: %.2f m".format(measuredHeightM), Toast.LENGTH_SHORT).show()
                advanceStep()
            }
            3 -> {
                if (pendingOpeningStart == null) {
                    pendingOpeningStart = posePoint
                    btnPrimary.text = "ESQUINA OPUESTA"
                } else {
                    val opening = RoomMeasureMath.buildOpening("Abertura", pendingOpeningStart!!, posePoint)
                    openings.add(opening)
                    pendingOpeningStart = null
                    btnPrimary.text = "AGREGAR PUERTA/VENTANA"
                    updateResults()
                }
            }
            4 -> {
                corners.clear()
                openings.clear()
                pendingOpeningStart = null
                measuredHeightM = 2.50
                step = 1
                tvStepGuide.text = "1. Mueve el teléfono despacio apuntando al piso y marca cada esquina."
                btnPrimary.text = "MARCAR ESQUINA (1)"
                btnMode.text = "SIGUIENTE PASO"
                updateResults()
            }
        }
    }

    private fun advanceStep() {
        when (step) {
            1 -> {
                if (corners.size < 3) {
                    Toast.makeText(this, "Marca al menos 3 esquinas del piso", Toast.LENGTH_SHORT).show()
                    return
                }
                step = 2
                tvStepGuide.text = "2. Apunta al techo en una esquina y toca para fijar la altura."
                btnPrimary.text = "FIJAR ALTURA"
            }
            2 -> {
                step = 3
                tvStepGuide.text = "3. (Opcional) Marca 2 esquinas opuestas de cada puerta o ventana."
                btnPrimary.text = "AGREGAR PUERTA/VENTANA"
                btnMode.text = "VER RESUMEN"
            }
            3 -> {
                step = 4
                tvStepGuide.text = "Resumen del cuarto listo para cotizar en 90 Grados"
                btnPrimary.text = "NUEVA MEDICIÓN"
                btnMode.text = "REINICIAR"
                updateResults()
            }
            4 -> handlePrimaryAction()
        }
    }

    private fun undoLast() {
        when {
            step == 3 && pendingOpeningStart != null -> {
                pendingOpeningStart = null
                btnPrimary.text = "AGREGAR PUERTA/VENTANA"
            }
            step == 3 && openings.isNotEmpty() -> {
                openings.removeAt(openings.lastIndex)
                updateResults()
            }
            corners.isNotEmpty() -> {
                corners.removeAt(corners.lastIndex)
                btnPrimary.text = "MARCAR ESQUINA (${corners.size + 1})"
                updateResults()
            }
        }
    }

    private fun updateResults() {
        val summary = RoomMeasureMath.buildSummary(corners, measuredHeightM, openings)
        tvResults.text = buildString {
            append("Piso: %.2f m²  |  Techo: %.2f m²
".format(summary.floorAreaM2, summary.ceilingAreaM2))
            append("Altura: %.2f m  |  Perímetro: %.2f m
".format(summary.heightM, summary.perimeterM))
            append("Paredes bruto: %.2f m²  |  Descuentos: %.2f m² (%d)
".format(
                summary.grossWallAreaM2, summary.openingsAreaM2, summary.openingsCount
            ))
            append("Paredes NETAS: %.2f m²".format(summary.netWallAreaM2))
        }
    }

    private fun pillDrawable(fillHex: String, strokeHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28f
            setColor(Color.parseColor(fillHex))
            setStroke(2, Color.parseColor(strokeHex))
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            arSession?.resume()
        } catch (_: Exception) { }
    }

    override fun onPause() {
        super.onPause()
        try {
            arSession?.pause()
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            arSession?.close()
            arSession = null
        } catch (_: Exception) { }
    }
}
