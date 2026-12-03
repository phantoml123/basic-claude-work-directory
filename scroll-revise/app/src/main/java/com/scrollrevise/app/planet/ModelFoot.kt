package com.scrollrevise.app.planet

/** Each building model's footprint (metres, x east and y north of where it's placed), from tools/models/install_planet_models.py. */
object ModelFoot {
    val of: Map<String, Foot> = mapOf(
        "battery" to Foot(-51.7, 33.0, -7.2, 4.8),
    )
}
