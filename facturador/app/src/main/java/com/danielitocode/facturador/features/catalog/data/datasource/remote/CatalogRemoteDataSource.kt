package com.danielitocode.facturador.features.catalog.data.datasource.remote

import com.danielitocode.facturador.features.catalog.data.dto.CatalogItemDto
import com.danielitocode.facturador.features.catalog.domain.entities.CatalogItemDraft
import com.danielitocode.facturador.features.catalog.data.mapper.toInsertMap
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order

class CatalogRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun listAll(): List<CatalogItemDto> {
        clientProvider.assertConfigured()
        return client
            .from("catalog_items")
            .select {
                order("sort_order", Order.ASCENDING)
            }
            .decodeList()
    }

    suspend fun getById(id: String): CatalogItemDto? {
        clientProvider.assertConfigured()
        return client
            .from("catalog_items")
            .select {
                filter { eq("id", id) }
            }
            .decodeSingleOrNull()
    }

    suspend fun insert(draft: CatalogItemDraft): CatalogItemDto {
        clientProvider.assertConfigured()
        val row = draft.toInsertMap()
        return client
            .from("catalog_items")
            .insert(row) {
                select()
            }
            .decodeSingle()
    }

    suspend fun update(id: String, draft: CatalogItemDraft): CatalogItemDto {
        clientProvider.assertConfigured()
        val row = draft.toInsertMap()
        return client
            .from("catalog_items")
            .update({
                row.forEach { (k, v) -> set(k, v) }
            }) {
                filter { eq("id", id) }
                select()
            }
            .decodeSingle()
    }

    suspend fun setActive(id: String, active: Boolean): CatalogItemDto {
        clientProvider.assertConfigured()
        return client
            .from("catalog_items")
            .update({
                set("is_active", active)
            }) {
                filter { eq("id", id) }
                select()
            }
            .decodeSingle()
    }

    suspend fun delete(id: String) {
        clientProvider.assertConfigured()
        client.from("catalog_items").delete {
            filter { eq("id", id) }
        }
    }
}
