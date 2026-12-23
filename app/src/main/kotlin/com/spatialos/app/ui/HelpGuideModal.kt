package com.spatialos.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import com.spatialos.app.R

/**
 * Persistent help and inspection guidance modal dialog.
 *
 * Explains:
 * - Two-handed handheld landscape ergonomics (phone in one hand, pinch with free hand)
 * - 3D leader line annotations & torque specs
 * - Component hiding & sub-assembly isolation
 * - 50% symmetric section cuts
 * - Exploded-view mechanical animation
 */
class HelpGuideModal(context: Context) : Dialog(context) {

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setCancelable(true)

        val view = LayoutInflater.from(context).inflate(R.layout.dialog_help_guide, null)
        setContentView(view)

        // Set dialog window width to 85% and height to 85% of display for perfect landscape ergonomics
        val displayMetrics = context.resources.displayMetrics
        val dialogWidth = (displayMetrics.widthPixels * 0.85).toInt()
        val dialogHeight = (displayMetrics.heightPixels * 0.85).toInt()
        window?.setLayout(dialogWidth, dialogHeight)

        view.findViewById<Button>(R.id.btnGotIt).setOnClickListener {
            dismiss()
        }
    }
}
