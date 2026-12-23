package com.spatialos.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.Window
import android.widget.Button
import android.widget.LinearLayout
import com.spatialos.app.R

/**
 * Modern rounded 2D storage picker dialog for selecting built-in 3D CAD models
 * or browsing the Android device's local file storage for custom binary glTF (.glb) assets.
 */
class StoragePickerModal(
    context: Context,
    private val onAssetModelSelected: (assetPath: String, modelName: String) -> Unit,
    private val onBrowseStorageRequested: () -> Unit
) : Dialog(context) {

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setCancelable(true)

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_storage_picker, null)
        setContentView(view)

        // Set dialog window width to 85% and height to 85% of display for perfect landscape ergonomics
        val displayMetrics = context.resources.displayMetrics
        val dialogWidth = (displayMetrics.widthPixels * 0.85).toInt()
        val dialogHeight = (displayMetrics.heightPixels * 0.85).toInt()
        window?.setLayout(dialogWidth, dialogHeight)

        // Preset 1: Commercial Jet Turbofan Engine (43 MB)
        view.findViewById<LinearLayout>(R.id.rowTurbofan).setOnClickListener {
            onAssetModelSelected("models/turbofan.glb", "Commercial Jet Turbofan Engine")
            dismiss()
        }

        // Preset 2: Disassembled V8 Engine Block (64 MB)
        view.findViewById<LinearLayout>(R.id.rowV8Engine).setOnClickListener {
            onAssetModelSelected("models/v8_engine.glb", "Disassembled V8 Engine Block")
            dismiss()
        }

        // Preset 3: Toyota 2JZ-GTE Inline-6 Engine (6.8 MB)
        view.findViewById<LinearLayout>(R.id.row2JZEngine).setOnClickListener {
            onAssetModelSelected("models/toyota_2jz.glb", "Toyota 2JZ-GTE Inline-6 Engine")
            dismiss()
        }

        // Preset 4: Concept Car Powertrain & Chassis (11 MB)
        view.findViewById<LinearLayout>(R.id.rowEngineModel).setOnClickListener {
            onAssetModelSelected("models/engine.glb", "Concept Car Powertrain & Chassis")
            dismiss()
        }

        // Preset 5: Sci-Fi Battle Helmet (3.7 MB)
        view.findViewById<LinearLayout>(R.id.rowHelmetModel).setOnClickListener {
            onAssetModelSelected("models/helmet.glb", "Sci-Fi Battle Helmet")
            dismiss()
        }

        // External Storage Browser: Browse Phone Files (.glb)
        view.findViewById<Button>(R.id.btnBrowseStorage).setOnClickListener {
            dismiss()
            onBrowseStorageRequested()
        }

        // Close / Dismiss Pill
        view.findViewById<Button>(R.id.btnClosePicker).setOnClickListener {
            dismiss()
        }
    }
}
