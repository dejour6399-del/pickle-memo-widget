package com.pickle.memowidget.ui

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import com.pickle.memowidget.data.AccountVault

/** 계정 카테고리 PIN 입력 창 (메인·목록·상세 공통). 맞으면 세션이 풀린다. */
fun promptAccountUnlock(
    context: Context,
    cancelable: Boolean = true,
    onCancel: (() -> Unit)? = null,
    onUnlocked: () -> Unit
) {
    if (AccountVault.isSessionUnlocked) {
        onUnlocked()
        return
    }
    val vault = AccountVault(context)
    val input = DarkUi.styleInput(EditText(context).apply {
        hint = "숫자 4자리"
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        filters = arrayOf(InputFilter.LengthFilter(4))
        gravity = Gravity.CENTER
        textSize = 18f
    }, context.resources.displayMetrics.density)
    DarkUi.showModal(
        context = context,
        title = if (vault.isPinSet()) "계정 잠금 해제" else "비밀번호 설정",
        subtitle = "4자리 비밀번호",
        bodyView = input,
        confirmText = "확인",
        cancelable = cancelable,
        onCancel = onCancel
    ) { dlg ->
        val pin = input.text.toString().trim()
        val ok = if (vault.isPinSet()) vault.verifyPin(pin) else vault.setPin(pin)
        if (ok) {
            dlg.dismiss()
            onUnlocked()
        } else {
            Toast.makeText(context, "PIN이 일치하지 않아요.", Toast.LENGTH_SHORT).show()
        }
    }
}
