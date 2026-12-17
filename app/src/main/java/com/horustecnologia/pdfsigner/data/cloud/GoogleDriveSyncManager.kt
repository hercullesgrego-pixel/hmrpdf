/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia
 * CNPJ: 44.771.640/0001-95 | Telefone: (62) 99219-7070 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.cloud

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.horustecnologia.pdfsigner.data.local.PdfDocumentEntity
import com.horustecnologia.pdfsigner.data.local.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class DriveAuthOutcome {
    data class Authorized(val email: String) : DriveAuthOutcome()
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveAuthOutcome()
    data class Error(val message: String) : DriveAuthOutcome()
}

sealed class DriveSyncResult {
    data class Success(val totalDocuments: Int, val favoriteCount: Int) : DriveSyncResult()
    data object SkippedWifiOnly : DriveSyncResult()
    data object NoNetwork : DriveSyncResult()
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveSyncResult()
    data class Error(val message: String) : DriveSyncResult()
}

/**
 * Gerencia autenticação OAuth 2.0 opcional com o Google Drive (escopo mínimo drive.file)
 * e sincronização de favoritos e progresso de leitura na pasta "HMRreader PDF".
 * O token de acesso permanece exclusivamente em memória (nunca gravado em disco nem em logs).
 */
class GoogleDriveSyncManager(
    private val context: Context,
    private val preferences: UserPreferences
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var cachedAccessToken: String? = null

    private fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(
                listOf(
                    Scope(SCOPE_DRIVE_FILE),
                    Scope(SCOPE_USERINFO_EMAIL)
                )
            )
            .build()
    }

    suspend fun requestAuthorization(): DriveAuthOutcome = withContext(Dispatchers.IO) {
        try {
            val result = Identity.getAuthorizationClient(context)
                .authorize(buildAuthorizationRequest())
                .await()

            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    return@withContext DriveAuthOutcome.NeedsResolution(pendingIntent)
                }
                return@withContext DriveAuthOutcome.Error(
                    "Não foi possível abrir a tela de autorização do Google Drive."
                )
            }

            val token = result.accessToken
            if (token.isNullOrBlank()) {
                return@withContext DriveAuthOutcome.Error(
                    "Autorização concluída sem token de acesso. Tente novamente."
                )
            }

            cachedAccessToken = token
            val email = fetchConnectedEmail(token) ?: "Conta Google conectada"
            preferences.setConnectedAccount(email)
            DriveAuthOutcome.Authorized(email)
        } catch (apiEx: ApiException) {
            DriveAuthOutcome.Error(
                "Não foi possível conectar ao Google Drive neste dispositivo (código ${apiEx.statusCode}). Verifique se há uma conta Google ativa."
            )
        } catch (ex: Exception) {
            DriveAuthOutcome.Error(
                "Falha ao iniciar conexão com o Google Drive: ${ex.localizedMessage ?: "tente novamente."}"
            )
        }
    }

    suspend fun handleAuthorizationIntent(data: Intent?): DriveAuthOutcome = withContext(Dispatchers.IO) {
        if (data == null) {
            return@withContext DriveAuthOutcome.Error("Conexão com o Google Drive cancelada.")
        }
        try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                return@withContext DriveAuthOutcome.Error("Autorização não concedida pelo usuário.")
            }

            cachedAccessToken = token
            val email = fetchConnectedEmail(token) ?: "Conta Google conectada"
            preferences.setConnectedAccount(email)
            DriveAuthOutcome.Authorized(email)
        } catch (apiEx: ApiException) {
            DriveAuthOutcome.Error("Autorização interrompida (código ${apiEx.statusCode}).")
        } catch (ex: Exception) {
            DriveAuthOutcome.Error("Erro ao concluir login no Google Drive: ${ex.localizedMessage ?: "tente novamente."}")
        }
    }

    suspend fun disconnect() {
        cachedAccessToken = null
        preferences.setConnectedAccount(null)
    }

    suspend fun syncLibraryMetadata(
        documents: List<PdfDocumentEntity>,
        wifiOnly: Boolean
    ): DriveSyncResult = withContext(Dispatchers.IO) {
        if (!hasActiveInternet()) {
            return@withContext DriveSyncResult.NoNetwork
        }
        if (wifiOnly && !isConnectedToWifi()) {
            return@withContext DriveSyncResult.SkippedWifiOnly
        }

        val token = cachedAccessToken ?: run {
            try {
                val auth = Identity.getAuthorizationClient(context)
                    .authorize(buildAuthorizationRequest())
                    .await()
                if (auth.hasResolution()) {
                    val pi = auth.pendingIntent
                    return@withContext if (pi != null) {
                        DriveSyncResult.NeedsResolution(pi)
                    } else {
                        DriveSyncResult.Error("Reautorize o acesso ao Google Drive.")
                    }
                }
                auth.accessToken?.also { cachedAccessToken = it }
            } catch (ex: Exception) {
                return@withContext DriveSyncResult.Error(
                    "Sessão do Google Drive indisponível. Reconecte sua conta."
                )
            }
        }

        if (token.isNullOrBlank()) {
            return@withContext DriveSyncResult.Error("Reconecte sua conta do Google Drive para sincronizar.")
        }

        try {
            val folderId = findOrCreateAppFolder(token)
                ?: return@withContext DriveSyncResult.Error("Não foi possível acessar a pasta $APP_FOLDER_NAME no Drive.")

            val payloadJson = buildSyncPayloadJson(documents)
            val existingFileId = findSyncMetadataFileId(token, folderId)

            val uploaded = if (existingFileId != null) {
                updateSyncFile(token, existingFileId, payloadJson)
            } else {
                createSyncFile(token, folderId, payloadJson)
            }

            if (!uploaded) {
                return@withContext DriveSyncResult.Error("Falha ao enviar dados de sincronização ao Google Drive.")
            }

            DriveSyncResult.Success(
                totalDocuments = documents.size,
                favoriteCount = documents.count { it.isFavorite }
            )
        } catch (ex: Exception) {
            DriveSyncResult.Error("Erro durante a sincronização: ${ex.localizedMessage ?: "tente novamente."}")
        }
    }

    private fun fetchConnectedEmail(accessToken: String): String? {
        val request = Request.Builder()
            .url(USERINFO_URL)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bodyStr = response.body?.string() ?: return null
            val json = JSONObject(bodyStr)
            return json.optString("email").takeIf { it.isNotBlank() }
        }
    }

    private fun findOrCreateAppFolder(accessToken: String): String? {
        val searchUrl = HttpUrl.Builder()
            .scheme("https")
            .host(GOOGLE_API_HOST)
            .addPathSegments("drive/v3/files")
            .addQueryParameter(
                "q",
                "name = '$APP_FOLDER_NAME' and mimeType = '$FOLDER_MIME_TYPE' and trashed = false"
            )
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id,name)")
            .build()

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(searchReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val id = files.getJSONObject(0).optString("id")
                    if (id.isNotBlank()) return id
                }
            }
        }

        val createMetadata = JSONObject().apply {
            put("name", APP_FOLDER_NAME)
            put("mimeType", FOLDER_MIME_TYPE)
        }

        val createReq = Request.Builder()
            .url("https://$GOOGLE_API_HOST/drive/v3/files?fields=id")
            .header("Authorization", "Bearer $accessToken")
            .post(createMetadata.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(createReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return JSONObject(resp.body?.string().orEmpty()).optString("id").takeIf { it.isNotBlank() }
        }
    }

    private fun findSyncMetadataFileId(accessToken: String, folderId: String): String? {
        val safeFolderId = folderId.replace("'", "")
        val searchUrl = HttpUrl.Builder()
            .scheme("https")
            .host(GOOGLE_API_HOST)
            .addPathSegments("drive/v3/files")
            .addQueryParameter(
                "q",
                "name = '$SYNC_FILE_NAME' and '$safeFolderId' in parents and trashed = false"
            )
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("fields", "files(id)")
            .build()

        val req = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
            if (files != null && files.length() > 0) {
                return files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() }
            }
            return null
        }
    }

    private fun createSyncFile(accessToken: String, folderId: String, payloadJson: String): Boolean {
        val boundary = "hmr_${UUID.randomUUID().toString().replace("-", "")}"
        val metadata = JSONObject().apply {
            put("name", SYNC_FILE_NAME)
            put("mimeType", "application/json")
            put("parents", JSONArray().put(folderId))
        }

        val multipartBody = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString()).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(payloadJson).append("\r\n")
            append("--").append(boundary).append("--")
        }

        val req = Request.Builder()
            .url("https://$GOOGLE_API_HOST/upload/drive/v3/files?uploadType=multipart")
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            return resp.isSuccessful
        }
    }

    private fun updateSyncFile(accessToken: String, fileId: String, payloadJson: String): Boolean {
        val updateUrl = HttpUrl.Builder()
            .scheme("https")
            .host(GOOGLE_API_HOST)
            .addPathSegments("upload/drive/v3/files")
            .addPathSegment(fileId)
            .addQueryParameter("uploadType", "media")
            .build()

        val req = Request.Builder()
            .url(updateUrl)
            .header("Authorization", "Bearer $accessToken")
            .patch(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            return resp.isSuccessful
        }
    }

    private fun buildSyncPayloadJson(documents: List<PdfDocumentEntity>): String {
        val docsArray = JSONArray()
        documents.forEach { doc ->
            docsArray.put(
                JSONObject().apply {
                    put("displayName", doc.displayName)
                    put("pageCount", doc.pageCount)
                    put("sizeBytes", doc.sizeBytes)
                    put("lastReadPage", doc.lastReadPage)
                    put("isFavorite", doc.isFavorite)
                    put("lastOpenedAt", doc.lastOpenedAt)
                }
            )
        }
        return JSONObject().apply {
            put("app", APP_FOLDER_NAME)
            put("syncedAtEpochMs", System.currentTimeMillis())
            put("documents", docsArray)
        }.toString(2)
    }

    private fun hasActiveInternet(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isConnectedToWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    companion object {
        private const val GOOGLE_API_HOST = "www.googleapis.com"
        private const val USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"
        private const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        private const val SCOPE_USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
        private const val APP_FOLDER_NAME = "HMRreader PDF"
        private const val SYNC_FILE_NAME = "hmrreader_library_sync.json"
        private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()
    }
}
