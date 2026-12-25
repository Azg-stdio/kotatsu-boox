package org.koitharu.kotatsu.core.eink

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.annotation.Keep
import androidx.appcompat.widget.AppCompatButton
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.theme.MaterialComponentsViewInflater

/** Makes the buttons of every layout go through [EInkShapes]. The e-ink theme refers to it by its name. */
@Keep
class EInkViewInflater : MaterialComponentsViewInflater() {

	override fun createButton(context: Context, attrs: AttributeSet): AppCompatButton =
		super.createButton(context, attrs).also(EInkShapes::protect)

	override fun createView(context: Context, name: String, attrs: AttributeSet): View? = when (name) {
		MaterialButton::class.java.name -> MaterialButton(context, attrs)
		FloatingActionButton::class.java.name -> FloatingActionButton(context, attrs)
		ExtendedFloatingActionButton::class.java.name -> ExtendedFloatingActionButton(context, attrs)
		else -> null
	}?.also(EInkShapes::protect)
}
