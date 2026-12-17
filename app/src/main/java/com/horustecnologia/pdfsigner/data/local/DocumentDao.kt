/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query("SELECT * FROM pdf_documents ORDER BY lastOpenedAt DESC")
    fun observeAllDocuments(): Flow<List<PdfDocumentEntity>>

    @Query("SELECT * FROM pdf_documents WHERE isFavorite = 1 ORDER BY lastOpenedAt DESC")
    fun observeFavorites(): Flow<List<PdfDocumentEntity>>

    @Query("SELECT * FROM pdf_documents WHERE uriString = :uriString LIMIT 1")
    suspend fun getDocumentByUri(uriString: String): PdfDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(document: PdfDocumentEntity)

    @Query("UPDATE pdf_documents SET isFavorite = :isFavorite WHERE uriString = :uriString")
    suspend fun updateFavorite(uriString: String, isFavorite: Boolean)

    @Query("UPDATE pdf_documents SET lastReadPage = :page, lastZoomScale = :zoom, lastOpenedAt = :timestamp WHERE uriString = :uriString")
    suspend fun updateReadingProgress(uriString: String, page: Int, zoom: Float, timestamp: Long)

    @Query("UPDATE pdf_documents SET pageCount = :pageCount WHERE uriString = :uriString")
    suspend fun updatePageCount(uriString: String, pageCount: Int)

    @Query("UPDATE pdf_documents SET hasLostPermission = :hasLostPermission WHERE uriString = :uriString")
    suspend fun updatePermissionStatus(uriString: String, hasLostPermission: Boolean)

    @Query("DELETE FROM pdf_documents WHERE uriString = :uriString")
    suspend fun removeFromHistory(uriString: String)

    @Query("DELETE FROM pdf_documents")
    suspend fun clearAll()
}
