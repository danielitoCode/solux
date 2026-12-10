package com.danielitocode.facturador.features.catalog.domain.entities

enum class CatalogItemType {
    PRODUCT,
    SERVICE;

    fun toDb(): String = name.lowercase()

    companion object {
        fun fromDb(raw: String?): CatalogItemType =
            if (raw.equals("service", ignoreCase = true)) SERVICE else PRODUCT
    }
}

enum class CatalogCategory(val db: String, val labelEs: String) {
    SOLAR_PANELS("solar_panels", "Paneles"),
    INVERTERS("inverters", "Inversores"),
    BATTERIES("batteries", "Baterías"),
    SOLAR_KITS("solar_kits", "Kits solares"),
    POWER_STATIONS("power_stations", "Estaciones"),
    GROUNDING("grounding", "Puesta a tierra"),
    ELECTRICAL_INSTALLATION("electrical_installation", "Instalación eléctrica"),
    ELECTRICAL_REPAIR("electrical_repair", "Reparación"),
    MAINTENANCE("maintenance", "Mantenimiento"),
    ADVISORY("advisory", "Asesoría");

    companion object {
        fun fromDb(raw: String?): CatalogCategory =
            entries.find { it.db.equals(raw, ignoreCase = true) } ?: SOLAR_PANELS
    }
}

enum class CatalogScope(val db: String, val labelEs: String) {
    EQUIPMENT_ONLY("equipment_only", "Solo equipo"),
    KIT_INSTALL("kit_install", "Kit + instalación"),
    INSTALL_ONLY("install_only", "Solo instalación"),
    MAINTENANCE("maintenance", "Mantenimiento"),
    ADVISORY("advisory", "Asesoría"),
    CUSTOM("custom", "Personalizado");

    companion object {
        fun fromDb(raw: String?): CatalogScope =
            entries.find { it.db.equals(raw, ignoreCase = true) } ?: EQUIPMENT_ONLY
    }
}

data class CatalogItem(
    val id: String,
    val type: CatalogItemType = CatalogItemType.PRODUCT,
    val category: CatalogCategory = CatalogCategory.SOLAR_PANELS,
    val name: String,
    val shortDescription: String = "",
    val description: String = "",
    val price: Double? = null,
    val currency: String = "USD",
    val imageUrl: String? = null,
    val imageUrls: List<String> = emptyList(),
    val features: List<String> = emptyList(),
    val provider: String? = null,
    val scope: CatalogScope = CatalogScope.EQUIPMENT_ONLY,
    val isActive: Boolean = true,
    val isFeatured: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: String = "",
    val updatedAt: String = ""
)

data class CatalogItemDraft(
    val id: String? = null,
    val type: CatalogItemType = CatalogItemType.PRODUCT,
    val category: CatalogCategory = CatalogCategory.SOLAR_PANELS,
    val name: String = "",
    val shortDescription: String = "",
    val description: String = "",
    val price: Double? = null,
    val currency: String = "USD",
    val imageUrl: String? = null,
    val imageUrls: List<String> = emptyList(),
    val provider: String? = null,
    val scope: CatalogScope = CatalogScope.EQUIPMENT_ONLY,
    val isActive: Boolean = true,
    val isFeatured: Boolean = false,
    val sortOrder: Int = 0
)
