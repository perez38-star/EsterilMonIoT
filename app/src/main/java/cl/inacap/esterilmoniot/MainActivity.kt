package cl.inacap.esterilmoniot

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import cl.inacap.esterilmoniot.databinding.ActivityMainBinding
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()

        // Si ya existe una sesión autenticada, pasa directo al monitor
        if (auth.currentUser != null) {
            irAMonitor()
            return
        }

        binding.btnIngresar.setOnClickListener {
            val correo = binding.etCorreo.text.toString().trim()
            val clave = binding.etPassword.text.toString().trim()

            if (correo.isEmpty() || clave.isEmpty()) {
                Toast.makeText(this, "Ingresa correo y contraseña", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            mostrarCarga(true)

            auth.signInWithEmailAndPassword(correo, clave)
                .addOnCompleteListener(this) { task ->
                    mostrarCarga(false)
                    if (task.isSuccessful) {
                        irAMonitor()
                    } else {
                        Toast.makeText(
                            this,
                            "Credenciales inválidas o sin conexión",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
        }
    }

    private fun mostrarCarga(cargando: Boolean) {
        binding.progressLogin.visibility = if (cargando) View.VISIBLE else View.GONE
        binding.btnIngresar.isEnabled = !cargando
    }

    private fun irAMonitor() {
        startActivity(Intent(this, MonitorActivity::class.java))
        finish()
    }
}