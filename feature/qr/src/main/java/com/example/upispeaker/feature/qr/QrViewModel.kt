package com.example.upispeaker.feature.qr

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.upispeaker.feature.qr.data.QrDatabase
import com.example.upispeaker.feature.qr.data.QrProfileEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Editable fields of a QR standee, produced by [com.example.upispeaker.feature.qr.ui.QrEditorSheet]. */
data class QrProfileDraft(
    val label: String,
    val upiId: String,
    val payeeName: String,
    val isPrimary: Boolean,
    val themeKey: String = QrCardTheme.DEFAULT.key,
    val useBlackQrMatrix: Boolean = true
)

/** Owns the saved QR standees for the whole activity. */
class QrViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = QrDatabase.getDatabase(application).qrProfileDao()

    val profiles: StateFlow<List<QrProfileEntity>> = dao.observeProfiles()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun save(existing: QrProfileEntity?, draft: QrProfileDraft) {
        val upiId = draft.upiId.trim()
        val payeeName = draft.payeeName.trim()
        if (upiId.isEmpty() || !upiId.contains('@') || payeeName.isEmpty()) return
        val label = draft.label.trim().ifBlank { payeeName }

        viewModelScope.launch {
            if (draft.isPrimary) dao.clearPrimary()
            if (existing == null) {
                dao.insert(
                    QrProfileEntity(
                        label = label,
                        upiId = upiId,
                        payeeName = payeeName,
                        isPrimary = draft.isPrimary,
                        sortOrder = dao.maxSortOrder() + 1,
                        themeKey = draft.themeKey,
                        useBlackQrMatrix = draft.useBlackQrMatrix
                    )
                )
            } else {
                dao.update(
                    existing.copy(
                        label = label,
                        upiId = upiId,
                        payeeName = payeeName,
                        isPrimary = draft.isPrimary,
                        themeKey = draft.themeKey,
                        useBlackQrMatrix = draft.useBlackQrMatrix
                    )
                )
            }
        }
    }

    fun delete(profile: QrProfileEntity) {
        viewModelScope.launch {
            dao.delete(profile)
            // Never leave the carousel without a primary standee.
            if (profile.isPrimary) {
                dao.firstProfile()?.let { dao.update(it.copy(isPrimary = true)) }
            }
        }
    }

    fun setPrimary(profile: QrProfileEntity) {
        viewModelScope.launch {
            dao.clearPrimary()
            dao.update(profile.copy(isPrimary = true))
        }
    }
}
