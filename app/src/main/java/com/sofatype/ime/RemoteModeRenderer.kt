package com.sofatype.ime

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.sofatype.ime.remote.RemoteInputServerManager

// NOTE: 远程模式 UI 渲染（副卡三态 / 主卡模式切换 / 状态行）；自 SofatypeImeService 平移，渲染顺序逐行等价。
class RemoteModeRenderer(
    private val context: Context,
    private val session: KeyboardSession,
    private val controller: RemoteModeController,
    private val candidatesBarController: CandidatesBarController,
) {

    var sideCard: FrameLayout? = null

    var remoteModeArea: LinearLayout? = null

    var remoteStatusDot: View? = null
    var remoteStatusText: TextView? = null
    var remoteStatusFrom: TextView? = null
    var remoteStatusPill: LinearLayout? = null

    var remoteBottomHint: TextView? = null

    var keyArea: FrameLayout? = null

    fun renderRemoteUi() {
        val state = RemoteUiState.of(
            serviceRunning = RemoteInputServerManager.isRunning(),
            pairedSessionActive = RemoteInputServerManager.hasPairedSession(),
            clientCode = RemoteInputServerManager.pairingEvents.pairedClientCode,
        )
        renderSideCard(state)
        renderMainCardMode(state)
    }

    private fun renderSideCard(state: RemoteUiState) {
        val container = sideCard ?: return
        applySideZoneGeometry(state.sideCardFace)
        session.guideButtonView = null
        when (state.sideCardFace) {
            RemoteSideCardFace.GUIDE -> showGuideFace(container)
            RemoteSideCardFace.PAIRING -> {
                val url = RemoteInputServerManager.pairingUrl()
                if (url != null) {
                    PairingCard.show(context, container, url)
                } else {
                    showGuideFace(container)
                }
            }
            RemoteSideCardFace.CONNECTED -> {
                val url = RemoteInputServerManager.pairingUrl()
                if (url != null) {
                    PairingCard.show(
                        context,
                        container,
                        url,
                        clientCode = state.clientCode,
                    )
                } else {
                    showGuideFace(container)
                }
            }
        }
        if (state.sideCardFace != RemoteSideCardFace.GUIDE) session.guideReturnKey = null
    }

    private fun applySideZoneGeometry(face: RemoteSideCardFace) {
        val zone = sideCard ?: return
        val lp = zone.layoutParams as? FrameLayout.LayoutParams ?: return
        when (face) {
            RemoteSideCardFace.GUIDE -> {
                lp.width = context.resources.getDimensionPixelSize(R.dimen.ime_guide_zone_width)
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                lp.topMargin = context.resources.getDimensionPixelSize(R.dimen.ime_side_zone_margin_v)
                lp.bottomMargin = context.resources.getDimensionPixelSize(R.dimen.ime_side_zone_margin_v)
                lp.gravity = Gravity.END or Gravity.FILL_VERTICAL
            }
            RemoteSideCardFace.PAIRING, RemoteSideCardFace.CONNECTED -> {
                lp.width = context.resources.getDimensionPixelSize(R.dimen.ime_qr_zone_width)
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.topMargin = context.resources.getDimensionPixelSize(R.dimen.ime_side_zone_margin_v)
                lp.bottomMargin = 0
                lp.gravity = Gravity.END or Gravity.TOP
            }
        }
        zone.layoutParams = lp
    }

    private fun showGuideFace(container: FrameLayout) {
        GuideCard.show(context, container) { controller.enterRemoteMode() }
        session.guideButtonView = container.findViewWithTag<View>(GuideCard.BUTTON_TAG)
    }

    fun renderMainCardMode(state: RemoteUiState) {
        val area = remoteModeArea ?: return
        val prevMode = session.lastRenderedMode

        when (state.status) {
            RemoteStatus.NOT_CONNECTED -> {
                remoteStatusDot?.setBackgroundResource(R.drawable.bg_status_dot_idle)
                remoteStatusText?.text = RemoteUiText.STATUS_NOT_CONNECTED
                remoteStatusText?.contentDescription = null
                hideStatusFromAndPill()
            }
            RemoteStatus.WAITING_SCAN -> renderWaitingStatus()
            RemoteStatus.CONNECTED -> renderConnectedStatus(state)
        }
        if (state.mode == RemoteMode.REMOTE) {
            area.visibility = View.VISIBLE
            remoteBottomHint?.visibility = View.VISIBLE
            keyArea?.visibility = View.GONE
            candidatesBarController.candidatesBar?.visibility = View.GONE
            session.resetCandidatePageState()
            if (prevMode != RemoteMode.REMOTE) {
                ImeTrace.d("remote mode -> REMOTE（status=${state.status}）")

                controller.restoreRemoteExitFocusability()
                session.keyboardView?.post { controller.remoteExitButton?.requestFocus(View.FOCUS_DOWN) }
            }
        } else {
            area.visibility = View.GONE
            remoteBottomHint?.visibility = View.GONE
            if (prevMode == RemoteMode.REMOTE) {
                ImeTrace.d("remote mode -> KEYBOARD")

                session.remoteReentryFocusPolicy.reset()
                controller.restoreRemoteExitFocusability()
                keyArea?.visibility = View.VISIBLE

                candidatesBarController.refreshCandidatesBar()
                session.keyboardView?.post {
                    session.keyViews[session.navigator.initialKey()]?.requestFocus(View.FOCUS_DOWN)
                }
            }
        }
        session.lastRenderedMode = state.mode
    }

    private fun renderWaitingStatus() {
        val noticeActive = RemoteInputServerManager.pairingEvents.isDisconnectNoticeActive
        if (noticeActive) {
            remoteStatusDot?.setBackgroundResource(R.drawable.bg_status_dot_idle)
            remoteStatusText?.text = RemoteUiText.STATUS_DISCONNECTED

            remoteStatusText?.contentDescription = "连接已断开，等待手机重新扫码"
        } else {
            remoteStatusDot?.setBackgroundResource(R.drawable.bg_status_dot_waiting)
            remoteStatusText?.text = RemoteUiText.STATUS_WAITING_SCAN
            remoteStatusText?.contentDescription = null
        }
        hideStatusFromAndPill()
    }

    private fun renderConnectedStatus(state: RemoteUiState) {
        remoteStatusDot?.setBackgroundResource(R.drawable.bg_status_dot_connected)
        remoteStatusText?.text = RemoteUiText.STATUS_CONNECTED
        remoteStatusText?.contentDescription = null
        val code = state.clientCode
        if (code != null) {
            remoteStatusFrom?.text = RemoteUiText.CONNECTED_FROM_LABEL
            remoteStatusFrom?.visibility = View.VISIBLE
            val pill = remoteStatusPill
            if (pill != null) {
                ClientCodePill.show(context, pill, code)
                pill.visibility = View.VISIBLE
            }
        } else {
            hideStatusFromAndPill()
        }
    }

    private fun hideStatusFromAndPill() {
        remoteStatusFrom?.visibility = View.GONE
        remoteStatusPill?.let {
            it.removeAllViews()
            it.visibility = View.GONE
        }
    }
}
