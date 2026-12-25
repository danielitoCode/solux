package com.danielitocode.facturador.features.projects.data.datasource.remote

import com.danielitocode.facturador.features.projects.data.dto.ProjectDto
import com.danielitocode.facturador.features.projects.data.mapper.toInsertMap
import com.danielitocode.facturador.features.projects.domain.entities.ProjectDraft
import com.danielitocode.facturador.infrastructure.data.supabase.SupabaseClientProvider
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order

class ProjectRemoteDataSource(
    private val clientProvider: SupabaseClientProvider = SupabaseClientProvider
) {
    private val client get() = clientProvider.client

    suspend fun listAll(): List<ProjectDto> {
        clientProvider.assertConfigured()
        return client
            .from("site_projects")
            .select {
                order("sort_order", Order.ASCENDING)
            }
            .decodeList()
    }

    suspend fun getById(id: String): ProjectDto? {
        clientProvider.assertConfigured()
        return client
            .from("site_projects")
            .select {
                filter { eq("id", id) }
            }
            .decodeSingleOrNull()
    }

    suspend fun insert(draft: ProjectDraft): ProjectDto {
        clientProvider.assertConfigured()
        val row = draft.toInsertMap()
        return client
            .from("site_projects")
            .insert(row) {
                select()
            }
            .decodeSingle()
    }

    suspend fun update(id: String, draft: ProjectDraft): ProjectDto {
        clientProvider.assertConfigured()
        val row = draft.toInsertMap()
        return client
            .from("site_projects")
            .update({
                row.forEach { (k, v) -> set(k, v) }
            }) {
                filter { eq("id", id) }
                select()
            }
            .decodeSingle()
    }

    suspend fun setPublished(id: String, published: Boolean): ProjectDto {
        clientProvider.assertConfigured()
        return client
            .from("site_projects")
            .update({
                set("is_published", published)
            }) {
                filter { eq("id", id) }
                select()
            }
            .decodeSingle()
    }

    suspend fun delete(id: String) {
        clientProvider.assertConfigured()
        client.from("site_projects").delete {
            filter { eq("id", id) }
        }
    }
}
