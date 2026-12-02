package cl.inacap.esterilmoniot

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import cl.inacap.esterilmoniot.databinding.ActivityMonitorBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MonitorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMonitorBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var dbRef: DatabaseReference

    private var ultimaTemp = 0.0
    private var ultimaHum = 0.0
    private var ultimoEstado = "SIN_DATOS"
    private var actualizandoSwitchDesdeFirebase = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMonitorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        val usuario = auth.currentUser
        if (usuario == null) {
            volverALogin()
            return
        }

        val correoUsuario = usuario.email ?: "usuario@hospitalteno.cl"
        binding.tvUsuario.text = "Sesión TLS: $correoUsuario"

        // REEMPLAZA ESTA URL por la URL exacta de tu Realtime Database en Firebase
        dbRef = FirebaseDatabase.getInstance("https://esterilmon-iot-default-rtdb.firebaseio.com/")
            .reference.child("bodega_esteril")

        escucharLecturaActual()
        escucharActuadorLed()
        escucharHistorial()

        // Control autenticado del LED con trazabilidad de usuario
        binding.switchLed.setOnCheckedChangeListener { _, isChecked ->
            if (actualizandoSwitchDesdeFirebase) return@setOnCheckedChangeListener

            val datosLed = mapOf(
                "encendido" to isChecked,
                "actualizado_por" to correoUsuario,
                "timestamp" to horaActual()
            )
            dbRef.child("actuador_led").setValue(datosLed)
                .addOnFailureListener {
                    Toast.makeText(this, "Error al enviar comando seguro", Toast.LENGTH_SHORT).show()
                }
        }

        // Guardar snapshot actual en el historial de Firebase
        binding.btnGuardarHistorial.setOnClickListener {
            val registro = mapOf(
                "temperatura" to ultimaTemp,
                "humedad" to ultimaHum,
                "estado" to ultimoEstado,
                "registrado_por" to correoUsuario,
                "timestamp" to horaActual()
            )
            dbRef.child("historial").push().setValue(registro)
                .addOnSuccessListener {
                    Toast.makeText(this, "Registro guardado en Firebase", Toast.LENGTH_SHORT).show()
                }
        }

        binding.btnCerrarSesion.setOnClickListener {
            auth.signOut()
            volverALogin()
        }
    }

    private fun escucharLecturaActual() {
        dbRef.child("lectura_actual").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val temp = snapshot.child("temperatura").getValue(Double::class.java) ?: return
                val hum = snapshot.child("humedad").getValue(Double::class.java) ?: return
                val estado = snapshot.child("estado").getValue(String::class.java) ?: "CONFORME"
                val ledFisico = snapshot.child("led_fisico").getValue(Boolean::class.java) ?: false

                ultimaTemp = temp
                ultimaHum = hum
                ultimoEstado = estado

                binding.tvTemperatura.text = String.format(Locale.US, "%.1f °C", temp)
                binding.tvHumedad.text = String.format(Locale.US, "%.1f %%", hum)
                binding.tvLedFisico.text = if (ledFisico) {
                    "Estado LED físico en ESP32: ENCENDIDO"
                } else {
                    "Estado LED físico en ESP32: APAGADO"
                }

                if (estado == "CONFORME") {
                    binding.tvEstadoBanner.text = "AMBIENTE CONFORME · APE 1.4"
                    binding.tvEstadoBanner.setBackgroundColor(Color.parseColor("#2E7D32"))
                } else {
                    binding.tvEstadoBanner.text = "ALERTA CRÍTICA: $estado"
                    binding.tvEstadoBanner.setBackgroundColor(Color.parseColor("#C62828"))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@MonitorActivity, "Acceso denegado o sin red", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun escucharActuadorLed() {
        dbRef.child("actuador_led").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val encendido = snapshot.child("encendido").getValue(Boolean::class.java) ?: false
                val quien = snapshot.child("actualizado_por").getValue(String::class.java) ?: "Sin datos"
                val cuando = snapshot.child("timestamp").getValue(String::class.java) ?: ""

                actualizandoSwitchDesdeFirebase = true
                binding.switchLed.isChecked = encendido
                actualizandoSwitchDesdeFirebase = false

                binding.tvUltimoControl.text = "Última acción: $quien ($cuando)"
            }

            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun escucharHistorial() {
        dbRef.child("historial").limitToLast(5).addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val lineas = mutableListOf<String>()
                for (item in snapshot.children) {
                    val t = item.child("temperatura").getValue(Double::class.java) ?: 0.0
                    val h = item.child("humedad").getValue(Double::class.java) ?: 0.0
                    val est = item.child("estado").getValue(String::class.java) ?: ""
                    val ts = item.child("timestamp").getValue(String::class.java) ?: ""
                    lineas.add("• $ts | ${t}°C · ${h}% | $est")
                }
                binding.tvHistorial.text = if (lineas.isEmpty()) {
                    "Sin registros guardados aún."
                } else {
                    lineas.reversed().joinToString("\n")
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun horaActual(): String {
        return SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date())
    }

    private fun volverALogin() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}