package com.example.brujuladigital

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.maplibre.android.MapLibre
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.OnMapReadyCallback
import org.maplibre.android.maps.Style
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions

class MapaActivity : FragmentActivity(), OnMapReadyCallback {

    private lateinit var mapView: MapView
    private lateinit var txtUbicacion: TextView
    private lateinit var btnActualizarUbicacion: Button
    private lateinit var btnVerDestino: Button
    private lateinit var btnCentrarEnMi: Button
    private lateinit var spinnerDestinos: Spinner

    private var mapa: MapLibreMap? = null
    private var estiloCargado = false

    private lateinit var clienteUbicacion: FusedLocationProviderClient
    private var cancelacion: CancellationTokenSource? = null
    private var ultimaUbicacion: Location? = null

    private var marcadorUbicacion: Marker? = null
    private var marcadorDestino: Marker? = null

    private val destinos = linkedMapOf(
        "Vigo" to LatLng(42.2406, -8.7207),
        "Madrid" to LatLng(40.4168, -3.7038),
        "Barcelona" to LatLng(41.3874, 2.1686)
    )

    private var destinoPendiente: String? = null

    private val solicitarPermisos = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permisos ->

        val precisa =
            permisos[Manifest.permission.ACCESS_FINE_LOCATION] == true

        val aproximada =
            permisos[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (precisa || aproximada) {
            obtenerUbicacion()
        } else {
            txtUbicacion.text = "Permiso de ubicación denegado"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        MapLibre.getInstance(this)
        setContentView(R.layout.activity_mapa)

        mapView = findViewById(R.id.mapView)
        txtUbicacion = findViewById(R.id.txtUbicacion)
        btnActualizarUbicacion = findViewById(R.id.btnActualizarUbicacion)
        btnVerDestino = findViewById(R.id.btnVerDestino)
        btnCentrarEnMi = findViewById(R.id.btnCentrarEnMi)
        spinnerDestinos = findViewById(R.id.spinnerDestinos)

        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync(this)

        clienteUbicacion = LocationServices
            .getFusedLocationProviderClient(this)

        configurarDestinos()

        btnActualizarUbicacion.setOnClickListener {
            comprobarPermisos()
        }

        btnVerDestino.setOnClickListener {
            val destino = spinnerDestinos.selectedItem.toString()
            mostrarDestino(destino)
        }

        btnCentrarEnMi.setOnClickListener {
            centrarEnMi()
        }

        comprobarPermisos()
    }

    // EJERCICIO1 1: Carga del mapa y posicion inicial
    override fun onMapReady(mapaRecibido: MapLibreMap) {

        mapa = mapaRecibido
        estiloCargado = false

        mapaRecibido.setStyle(
            Style.Builder().fromUri(
                "https://tiles.openfreemap.org/styles/liberty"
            )
        ) {
            estiloCargado = true

            moverCamara(
                LatLng(42.3367, -7.8641),
                13.0
            )

            mostrarUbicacionEnMapa()

            destinoPendiente?.let {
                mostrarDestino(it)
            }
        }
    }

    // EJERCICIO 2: Permisos de ubicacion
    private fun comprobarPermisos() {

        val precisa = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val aproximada = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (precisa || aproximada) {
            obtenerUbicacion()
        } else {
            solicitarPermisos.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // EJERCICIO 3: Obtener ubicacion
    @SuppressLint("MissingPermission")
    private fun obtenerUbicacion() {

        val precisa = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val aproximada = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        cancelarSolicitud()

        if (!precisa && !aproximada) {
            txtUbicacion.text = "No hay permisos de ubicación"
            return
        }

        txtUbicacion.text = "Obteniendo ubicación..."

        val prioridad = if (precisa) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        // Tiempo maximo de espera: 20 segundos
        val solicitud = CurrentLocationRequest.Builder()
            .setPriority(prioridad)
            .setDurationMillis(20000L)
            .setMaxUpdateAgeMillis(0L)
            .build()

        val token = CancellationTokenSource()
        cancelacion = token

        try {
            clienteUbicacion.getCurrentLocation(
                solicitud,
                token.token
            ).addOnSuccessListener { ubicacion ->

                if (cancelacion === token) {

                    cancelacion = null

                    if (ubicacion != null) {
                        ultimaUbicacion = ubicacion

                        mostrarDatosUbicacion(ubicacion)
                        mostrarUbicacionEnMapa()
                    } else {
                        txtUbicacion.text =
                            "No se ha podido obtener la ubicación"
                    }
                }

            }.addOnFailureListener {

                if (cancelacion === token) {
                    cancelacion = null
                    txtUbicacion.text =
                        "Error al obtener la ubicación"
                }
            }

        } catch (e: SecurityException) {
            cancelarSolicitud()
            txtUbicacion.text =
                "Error de permisos de ubicación"
        }
    }

    private fun mostrarDatosUbicacion(ubicacion: Location) {

        txtUbicacion.text =
            "Latitud: ${ubicacion.latitude}\n" +
                    "Longitud: ${ubicacion.longitude}\n" +
                    "Precisión: ${ubicacion.accuracy} m"
    }

    // EJERCICIO 4: Marcador de mi ubicacion
    private fun mostrarUbicacionEnMapa() {

        val mapaActual = mapa ?: return
        val ubicacion = ultimaUbicacion ?: return

        if (!estiloCargado) {
            return
        }

        val coordenadas = LatLng(
            ubicacion.latitude,
            ubicacion.longitude
        )

        marcadorUbicacion?.let {
            mapaActual.removeMarker(it)
        }

        marcadorUbicacion = mapaActual.addMarker(
            MarkerOptions()
                .position(coordenadas)
                .title("Mi ubicación")
        )

        moverCamara(coordenadas, 16.0)
    }

    // EJERCICIO 5: Selector de destinos
    private fun configurarDestinos() {

        val adaptador = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            destinos.keys.toList()
        )

        adaptador.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        spinnerDestinos.adapter = adaptador
    }

    private fun mostrarDestino(nombre: String) {

        val coordenadas = destinos[nombre] ?: return
        val mapaActual = mapa

        if (mapaActual == null || !estiloCargado) {
            destinoPendiente = nombre

            Toast.makeText(
                this,
                "Esperando a que se cargue el mapa",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        destinoPendiente = null

        marcadorDestino?.let {
            mapaActual.removeMarker(it)
        }

        marcadorDestino = mapaActual.addMarker(
            MarkerOptions()
                .position(coordenadas)
                .title(nombre)
        )

        moverCamara(coordenadas, 13.0)
    }

    // EJERCICIO 6: Volver a la ultima ubicacion
    private fun centrarEnMi() {

        val ubicacion = ultimaUbicacion

        if (ubicacion == null) {
            Toast.makeText(
                this,
                "Todavía no hay una ubicación disponible",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        if (!estiloCargado) {
            Toast.makeText(
                this,
                "El mapa todavía se está cargando",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val coordenadas = LatLng(
            ubicacion.latitude,
            ubicacion.longitude
        )

        moverCamara(coordenadas, 16.0)
    }

    private fun moverCamara(
        coordenadas: LatLng,
        zoom: Double
    ) {

        val posicion = CameraPosition.Builder()
            .target(coordenadas)
            .zoom(zoom)
            .build()

        mapa?.cameraPosition = posicion
    }

    private fun cancelarSolicitud() {
        val token = cancelacion
        cancelacion = null
        token?.cancel()
    }

    // Ciclo de vida del mapa
    override fun onStart() {
        super.onStart()
        mapView.onStart()
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        mapView.onPause()
        super.onPause()
    }

    override fun onStop() {

        if (cancelacion != null) {

            cancelarSolicitud()

            val ubicacion = ultimaUbicacion

            if (ubicacion != null) {
                mostrarDatosUbicacion(ubicacion)
            } else {
                txtUbicacion.text = "Solicitud de ubicación cancelada"
            }
        }

        mapView.onStop()
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        mapView.onLowMemory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        mapView.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        cancelarSolicitud()
        mapView.onDestroy()
        super.onDestroy()
    }
}
