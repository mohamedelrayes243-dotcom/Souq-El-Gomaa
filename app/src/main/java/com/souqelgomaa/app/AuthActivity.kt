package com.souqelgomaa.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.FirebaseException
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.concurrent.TimeUnit

class AuthActivity : ComponentActivity() {

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var verificationId: String? = null
    private var photoUri: Uri? = null
    private var photoView: ImageView? = null

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            photoUri = uri
            photoView?.setImageURI(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initFirebase(this)
        auth.setLanguageCode("ar")
        if (auth.currentUser?.phoneNumber != null) checkProfile() else showPhoneScreen()
    }

    private fun showPhoneScreen() {
        val phone = input("رقم الموبايل (01xxxxxxxxx)", InputType.TYPE_CLASS_PHONE)
        screen(phone, button("ابعت الكود") { btn ->
            val number = phone.text.toString().trim()
            if (!number.matches(Regex("01[0125][0-9]{8}"))) phone.error = "رقم غير صحيح"
            else {
                btn.isEnabled = false
                sendCode("+2$number", btn)
            }
        })
    }

    private fun sendCode(number: String, btn: Button) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                signIn(credential, null)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                btn.isEnabled = true
                toast("فشل إرسال الكود: ${e.localizedMessage}")
            }

            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                verificationId = id
                showCodeScreen()
            }
        }
        PhoneAuthProvider.verifyPhoneNumber(
            PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(number)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(this)
                .setCallbacks(callbacks)
                .build()
        )
    }

    private fun showCodeScreen() {
        val code = input("الكود (6 أرقام)", InputType.TYPE_CLASS_NUMBER)
        screen(code, button("تأكيد") { btn ->
            val value = code.text.toString().trim()
            val id = verificationId
            if (value.length != 6 || id == null) code.error = "اكتب الكود كامل"
            else {
                btn.isEnabled = false
                signIn(PhoneAuthProvider.getCredential(id, value), btn)
            }
        }, button("تغيير الرقم") { showPhoneScreen() })
    }

    private fun signIn(credential: PhoneAuthCredential, btn: Button?) {
        auth.signInWithCredential(credential)
            .addOnSuccessListener { checkProfile() }
            .addOnFailureListener {
                btn?.isEnabled = true
                toast("الكود غلط أو انتهى")
            }
    }

    // لو العميل مسجل قبل كده يدخل على طول
    private fun checkProfile() {
        val user = auth.currentUser ?: return showPhoneScreen()
        screen(ProgressBar(this))
        db.collection("customers").document(user.uid).get()
            .addOnSuccessListener { doc ->
                if (!doc.getString("name").isNullOrBlank()) openStore() else showProfileScreen()
            }
            .addOnFailureListener {
                screen(button("مفيش اتصال، حاول تاني") { checkProfile() })
            }
    }

    private fun showProfileScreen() {
        val image = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_camera)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(120), dp(120))
            setOnClickListener { pickPhoto.launch("image/*") }
        }
        photoView = image
        photoUri?.let { image.setImageURI(it) }
        val name = input("اسمك", InputType.TYPE_CLASS_TEXT)
        screen(image, button("اختار صورتك (اختياري)") { pickPhoto.launch("image/*") }, name,
            button("تم التسجيل") { btn ->
                val value = name.text.toString().trim()
                if (value.isEmpty()) name.error = "اكتب اسمك"
                else {
                    btn.isEnabled = false
                    saveProfile(value, btn)
                }
            })
    }

    private fun saveProfile(name: String, btn: Button) {
        val user = auth.currentUser ?: return showPhoneScreen()
        val data = mutableMapOf<String, Any>("name" to name, "phone" to (user.phoneNumber ?: ""))
        photoUri?.let { uri -> runCatching { smallPhoto(uri) }.getOrNull()?.let { data["photo"] = it } }
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build())
        db.collection("customers").document(user.uid).set(data, SetOptions.merge())
            .addOnSuccessListener { openStore() }
            .addOnFailureListener {
                btn.isEnabled = true
                toast("فشل الحفظ: ${it.localizedMessage}")
            }
    }

    // صورة صغيرة تتحفظ جوه حساب العميل (من غير Firebase Storage)
    private fun smallPhoto(uri: Uri): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 400) sample *= 2
        val bitmap = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun openStore() {
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    private fun screen(vararg views: View) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        views.forEach { box.addView(it) }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            fitsSystemWindows = true
            addView(box)
        })
    }

    private fun input(label: String, type: Int) = EditText(this).apply {
        hint = label
        inputType = type
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }

    private fun button(label: String, onClick: (Button) -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick(this) }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
