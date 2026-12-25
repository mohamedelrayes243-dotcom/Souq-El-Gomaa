package com.example.souqelgomaa // غيّره لنفس الـ package بتاع MainActivity

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.FirebaseException
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import java.util.concurrent.TimeUnit

class AuthActivity : ComponentActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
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
        auth.setLanguageCode("ar")
        if (auth.currentUser != null) checkProfile() else showPhoneScreen()
    }

    // 1) رقم الموبايل
    private fun showPhoneScreen() {
        val phone = input("رقم الموبايل (01xxxxxxxxx)", InputType.TYPE_CLASS_PHONE)
        screen(phone, button("ابعت الكود") { btn ->
            val number = phone.text.toString().trim()
            if (!number.matches(Regex("01[0125][0-9]{8}"))) {
                phone.error = "رقم غير صحيح"
                return@button
            }
            btn.isEnabled = false
            sendCode("+2$number", btn)
        })
    }

    private fun sendCode(number: String, btn: Button) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            // أحياناً أندرويد بيتأكد من الكود لوحده
            override fun onVerificationCompleted(credential: PhoneAuthCredential) = signIn(credential, null)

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

    // 2) إدخال الكود
    private fun showCodeScreen() {
        val code = input("الكود (6 أرقام)", InputType.TYPE_CLASS_NUMBER)
        screen(code, button("تأكيد") { btn ->
            val value = code.text.toString().trim()
            val id = verificationId
            if (value.length != 6 || id == null) {
                code.error = "اكتب الكود كامل"
                return@button
            }
            btn.isEnabled = false
            signIn(PhoneAuthProvider.getCredential(id, value), btn)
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
        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { doc ->
                if (!doc.getString("name").isNullOrBlank()) openStore()
                else showProfileScreen(isNew = !doc.exists())
            }
            .addOnFailureListener {
                screen(button("مفيش اتصال، حاول تاني") { checkProfile() })
            }
    }

    // 3) الاسم والصورة (أول مرة بس)
    private fun showProfileScreen(isNew: Boolean) {
        val image = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_camera)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(120), dp(120))
            setOnClickListener { pickPhoto.launch("image/*") }
        }
        photoView = image
        photoUri?.let { image.setImageURI(it) }
        val name = input("اسمك", InputType.TYPE_CLASS_TEXT)
        screen(image, button("اختار صورتك") { pickPhoto.launch("image/*") }, name,
            button("تم التسجيل") { btn ->
                val value = name.text.toString().trim()
                val uri = photoUri
                if (value.isEmpty()) name.error = "اكتب اسمك"
                else if (uri == null) toast("اختار صورة")
                else {
                    btn.isEnabled = false
                    saveProfile(value, uri, isNew, btn)
                }
            })
    }

    private fun saveProfile(name: String, uri: Uri, isNew: Boolean, btn: Button) {
        val user = auth.currentUser ?: return showPhoneScreen()
        val ref = FirebaseStorage.getInstance().reference.child("profile_photos/${user.uid}")
        val fail = { e: Exception ->
            btn.isEnabled = true
            toast("فشل الحفظ: ${e.localizedMessage}")
        }
        ref.putFile(uri).addOnSuccessListener {
            ref.downloadUrl.addOnSuccessListener { url ->
                val data = mutableMapOf<String, Any>(
                    "name" to name,
                    "photoUrl" to url.toString(),
                    "phone" to (user.phoneNumber ?: "")
                )
                if (isNew) data["role"] = "customer"
                db.collection("users").document(user.uid).set(data, SetOptions.merge())
                    .addOnSuccessListener { openStore() }
                    .addOnFailureListener { fail(it) }
            }.addOnFailureListener { fail(it) }
        }.addOnFailureListener { fail(it) }
    }

    private fun openStore() {
        startActivity(Intent(this, MainActivity::class.java)) // شاشة المتجر
        finish()
    }

    // أدوات بناء الشاشة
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