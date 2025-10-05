package com.example.gps_sender

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var tvLocation: TextView
    private lateinit var btnReset: Button
    private val client = OkHttpClient()

    private val serverUrl = " https://95b0379c71a5.ngrok-free.app" // Change to your Flask server IP
    private val vehicleId = "KA25AB1234"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvLocation = findViewById(R.id.tvLocation)
        btnReset = findViewById(R.id.btnReset)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        btnReset.setOnClickListener { resetDistance() }
        checkLocationPermission()
    }

    private fun checkLocationPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                100
            )
        } else {
            startLocationUpdates()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates()
        } else {
            tvLocation.text = "❌ Location permission denied"
        }
    }

    private fun startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
            .setMinUpdateIntervalMillis(1000)
            .build()

        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, mainLooper)
    }

    private fun stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { location ->
                val lat = location.latitude
                val lng = location.longitude
                val speed = location.speed.toDouble() // in m/s
                tvLocation.text = "📍 Lat: $lat\nLng: $lng\n⚡ Speed: ${"%.1f".format(speed*3.6)} km/h"
                sendLocationToServer(lat, lng, speed)
            }
        }
    }



    private fun sendLocationToServer(latitude: Double, longitude: Double, speed: Double) {
        val json = JSONObject().apply {
            put("vehicle_id", vehicleId)
            put("latitude", latitude)
            put("longitude", longitude)
            put("speed", speed)
        }
        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url("$serverUrl/update_location")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { tvLocation.append("\n⚠️ Failed to send location") }
            }

            override fun onResponse(call: Call, response: Response) {
                response.close()
                fetchTotalDistance()
            }
        })
    }




    private fun fetchTotalDistance() {
        val request = Request.Builder()
            .url("$serverUrl/get_distance/$vehicleId")
            .get()
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val responseBody = it.body?.string()
                    val json = JSONObject(responseBody ?: "{}")
                    val totalDistance = json.optDouble("distance_m", 0.0)

                    runOnUiThread {
                        tvLocation.append("\n🛣 Distance: ${"%.2f".format(totalDistance / 1000)} km")
                    }
                }
            }
        })
    }

    private fun resetDistance() {
        val request = Request.Builder()
            .url("$serverUrl/reset/$vehicleId")
            .post("".toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}

            override fun onResponse(call: Call, response: Response) {
                runOnUiThread { tvLocation.append("\n🔄 Distance Reset") }
                response.close()
            }
        })
    }

    override fun onResume() { super.onResume(); startLocationUpdates() }
    override fun onPause() { super.onPause(); stopLocationUpdates() }
}
