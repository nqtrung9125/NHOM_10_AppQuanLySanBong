package com.nhom10.appquanlysanbong.ui.reception

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CreateMatchProposal
import com.nhom10.appquanlysanbong.data.remote.MatchCourtQuote
import com.nhom10.appquanlysanbong.data.remote.MatchProposalItem
import com.nhom10.appquanlysanbong.data.remote.MatchRequestItem
import com.nhom10.appquanlysanbong.data.remote.MatchmakingApiRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.matchmaking.matchDateButton
import com.nhom10.appquanlysanbong.ui.matchmaking.matchPickDate
import com.nhom10.appquanlysanbong.ui.matchmaking.matchPickTime
import com.nhom10.appquanlysanbong.ui.matchmaking.matchProposal
import com.nhom10.appquanlysanbong.ui.matchmaking.matchRequest
import com.nhom10.appquanlysanbong.ui.matchmaking.matchTimeButton
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ReceptionMatchmakingFragment : WorkspaceFragment() {
    private val requestId get() = arguments?.getString("request")
    private val partnerId get() = arguments?.getString("partner")
    private val proposalId get() = arguments?.getString("proposal")
    override val title get() = when {
        proposalId != null -> "Chi tiết đề xuất cáp kèo"
        partnerId != null -> "Gửi đề xuất cáp kèo"
        requestId != null -> "Yêu cầu phù hợp"
        else -> "Cáp kèo tại quầy"
    }
    override val role = Role.RECEPTION

    private var job: Job? = null
    private var busy = false
    private var error: String? = null
    private var success: String? = null
    private var proposalsTab = false
    private var page = 1
    private var query = ""
    private var sport: String? = null
    private var day: String? = null
    private var start: String? = null
    private var end: String? = null
    private var note = ""
    private var sports: List<ReceptionSport>? = null
    private var requests: ReceptionPage<MatchRequestItem>? = null
    private var proposals: ReceptionPage<MatchProposalItem>? = null
    private var first: MatchRequestItem? = null
    private var second: MatchRequestItem? = null
    private var proposal: MatchProposalItem? = null
    private var quotes: List<MatchCourtQuote>? = null
    private var selected: MatchCourtQuote? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        page = savedInstanceState?.getInt("page", 1) ?: 1
        proposalsTab = savedInstanceState?.getBoolean("proposals") ?: false
        query = savedInstanceState?.getString("query").orEmpty()
        sport = savedInstanceState?.getString("sport")
        day = savedInstanceState?.getString("day")
        start = savedInstanceState?.getString("start")
        end = savedInstanceState?.getString("end")
        note = savedInstanceState?.getString("note").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", page)
        outState.putBoolean("proposals", proposalsTab)
        outState.putString("query", query)
        outState.putString("sport", sport)
        outState.putString("day", day)
        outState.putString("start", start)
        outState.putString("end", end)
        outState.putString("note", note)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    override fun onPause() {
        job?.cancel()
        busy = false
        super.onPause()
    }

    private fun reload() = remote {
        val detail = proposalId
        val base = requestId
        val partner = partnerId
        when {
            detail != null -> {
                proposal = null
                proposal = receive(MatchmakingApiRepository.proposal(detail))
            }
            base != null -> {
                clearQuote()
                first = null
                second = null
                requests = null
                first = receive(MatchmakingApiRepository.request(base))
                if (first != null) {
                    if (partner == null) requests = receive(MatchmakingApiRepository.compatible(base, page))
                    else second = receive(MatchmakingApiRepository.request(partner))
                }
            }
            proposalsTab -> {
                proposals = null
                proposals = receive(MatchmakingApiRepository.proposals(page))
            }
            else -> {
                requests = null
                if (sports == null) sports = receive(MatchmakingApiRepository.sports())
                val filterError = error
                requests = receive(MatchmakingApiRepository.requests(query.trim().ifEmpty { null }, sport, day, page))
                if (error == null) error = filterError
            }
        }
    }

    override fun WorkspaceContent.content() {
        if (busy) {
            emptyState("Đang xử lý…")
            return
        }
        success?.let { notice(it, Tone.SUCCESS) }
        error?.let { notice(it, Tone.DANGER) }
        button("Tải lại") {
            if (partnerId != null) clearQuote()
            reload()
        }
        val shown = proposal
        when {
            shown != null -> proposalDetail(shown)
            proposalId != null -> Unit
            partnerId != null -> {
                val a = first
                val b = second
                if (a != null && b != null) proposalForm(a, b)
            }
            requestId != null -> compatibleRequests()
            else -> lists()
        }
    }

    private fun WorkspaceContent.lists() {
        filters(requireContext(), listOf("Đang chờ ghép", "Đề xuất đã gửi"), if (proposalsTab) 1 else 0) {
            proposalsTab = it == 1
            page = 1
            reload()
        }
        if (proposalsTab) {
            val data = proposals ?: return
            if (data.items.isEmpty()) emptyState("Chưa có đề xuất cáp kèo.")
            data.items.forEach { item ->
                matchProposal(item) {
                    button("Xem chi tiết") { navigator.navigateTo(open(proposal = item.maDeXuat)) }
                }
            }
            pagination(data)
            return
        }

        receptionLookup(requireContext(), query, "Mã yêu cầu hoặc tên khách", onChange = { query = it }) {
            query = it
            page = 1
            reload()
        }
        val options = sports.orEmpty()
        if (options.isNotEmpty()) {
            button(options.firstOrNull { it.maMon == sport }?.tenMon ?: "Tất cả môn") {
                choose("Lọc môn thể thao", listOf("Tất cả môn") + options.map { it.tenMon }) {
                    sport = options.getOrNull(it - 1)?.maMon
                    page = 1
                    reload()
                }
            }
        }
        matchDateButton("Ngày rảnh", day) {
            matchPickDate(day) { day = it; page = 1; reload() }
        }
        if (day != null) button("Bỏ lọc ngày") { day = null; page = 1; reload() }
        val data = requests ?: return
        if (data.items.isEmpty()) emptyState("Không có yêu cầu đang chờ phù hợp.")
        data.items.forEach { item ->
            matchRequest(item) {
                button("Xem yêu cầu và tìm đối thủ") { navigator.navigateTo(open(request = item.maYeuCau)) }
            }
        }
        pagination(data)
    }

    private fun WorkspaceContent.compatibleRequests() {
        val a = first ?: return
        heading("Bên A")
        matchRequest(a)
        heading("Có thể ghép làm bên B")
        val data = requests ?: return
        if (data.items.isEmpty()) emptyState("Chưa có yêu cầu phù hợp.")
        data.items.forEach { b ->
            matchRequest(b) {
                button("Chọn bên B") { navigator.navigateTo(open(request = a.maYeuCau, partner = b.maYeuCau)) }
            }
        }
        pagination(data)
    }

    private fun WorkspaceContent.proposalForm(a: MatchRequestItem, b: MatchRequestItem) {
        val commonStart = maxOf(a.batDauRanh, b.batDauRanh)
        val commonEnd = minOf(a.ketThucRanh, b.ketThucRanh)
        card("Thông tin hai bên") {
            valueRow("Bên A · Đứng tên phiếu", "${a.hoTen} · ${a.maYeuCau}")
            valueRow("Bên B", "${b.hoTen} · ${b.maYeuCau}")
            valueRow("Môn", a.tenMon)
            valueRow("Tổng số người", (a.soNguoi + b.soNguoi).toString())
            valueRow("Cùng rảnh từ", commonStart.sqlDateTimeLabel())
            valueRow("Cùng rảnh đến", commonEnd.sqlDateTimeLabel())
        }
        card("Giờ chơi và sân") {
            matchDateButton("Ngày chơi", day) {
                matchPickDate(day ?: commonStart.substringBefore('T')) { day = it; slotChanged() }
            }
            matchTimeButton("Bắt đầu", start) {
                matchPickTime(start ?: commonStart.substringAfter('T')) { start = it; slotChanged() }
            }
            matchTimeButton("Kết thúc", end) {
                matchPickTime(end ?: commonEnd.substringAfter('T')) { end = it; slotChanged() }
            }
            button("Tìm sân trống và xem giá") {
                val slot = slot(commonStart, commonEnd) ?: return@button
                clearQuote()
                remote { quotes = receive(MatchmakingApiRepository.courts(a.maYeuCau, b.maYeuCau, slot.first, slot.second)) }
            }
            quotes?.let { options ->
                if (options.isEmpty()) emptyState("Không có sân trống đủ sức chứa và có giá trong khung giờ này.")
                else button(selected?.tenSan ?: "Chọn sân") {
                    choose("Chọn sân", options.map { "${it.tenSan} · ${it.tienSan.vnd()}" }) {
                        selected = options[it]
                        render()
                    }
                }
            }
        }

        val quote = selected ?: return
        card("Báo giá dự kiến") {
            valueRow("Sân", "${quote.tenSan} · ${quote.maSan}")
            valueRow("Tổng sức chứa", quote.sucChua.toString())
            valueRow("Tiền thuê", quote.tienSan.vnd())
            valueRow("Tiền cọc", quote.tienCoc.vnd(), emphasized = true)
            paragraph("Sân được giữ khi cả hai đồng ý và Backend tạo phiếu. Giá được xác định lại khi tạo phiếu.")
            input("Ghi chú (tùy chọn)", note).apply {
                filters = arrayOf(android.text.InputFilter.LengthFilter(250))
                doAfterTextChanged { note = it?.toString().orEmpty() }
            }
            button("Gửi đề xuất cho hai bên", primary = true) {
                val slot = slot(commonStart, commonEnd) ?: return@button
                val command = CreateMatchProposal(a.maYeuCau, b.maYeuCau, quote.maSan, slot.first,
                    slot.second, quote.tienSan, quote.tienCoc, note.trim().ifEmpty { null })
                confirm("Xác nhận gửi đề xuất", "${a.hoTen} và ${b.hoTen} sẽ thấy đề xuất tại ${quote.tenSan}.") {
                    remote {
                        val item = receive(MatchmakingApiRepository.propose(command))
                        if (item != null) {
                            navigator.navigateTo(open(proposal = item.maDeXuat))
                        } else clearQuote()
                    }
                }
            }
        }
    }

    private fun WorkspaceContent.proposalDetail(item: MatchProposalItem) {
        matchProposal(item) {
            valueRow("Yêu cầu bên A", item.maYeuCauA)
            valueRow("Yêu cầu bên B", item.maYeuCauB)
            item.maDatSan?.let { id ->
                button("Mở phiếu đặt sân", primary = true) { navigator.navigateTo(ReceptionDetailsFragment.booking(id)) }
            }
            if (item.trangThai == "CHO_PHAN_HOI" && item.maDatSan == null) {
                button(if (item.trangThaiHienThi == "HET_GIO") "Hủy đề xuất hết giờ" else "Hủy đề xuất") {
                    confirm("Xác nhận hủy đề xuất", "Các yêu cầu vẫn còn giờ rảnh có thể được ghép lại.") {
                        remote {
                            val updated = receive(MatchmakingApiRepository.cancel(item.maDeXuat))
                            if (updated != null) {
                                proposal = updated
                                success = "Đã hủy đề xuất."
                            } else {
                                val operationError = error
                                proposal = receive(MatchmakingApiRepository.proposal(item.maDeXuat))
                                error = operationError ?: error
                            }
                        }
                    }
                }
            }
        }
    }

    private fun slot(commonStart: String, commonEnd: String): Pair<String, String>? {
        val date = day
        val from = start
        val to = end
        if (date != null && from != null && to != null && from < to) {
            val firstTime = "${date}T$from"
            val lastTime = "${date}T$to"
            if (firstTime >= commonStart && lastTime <= commonEnd) return firstTime to lastTime
        }
        error = "Chọn giờ bắt đầu và kết thúc trong cùng ngày và trong khoảng rảnh chung."
        render()
        return null
    }

    private fun slotChanged() {
        clearQuote()
        error = null
        render()
    }

    private fun clearQuote() {
        quotes = null
        selected = null
    }

    private fun WorkspaceContent.pagination(data: ReceptionPage<*>) {
        receptionPageNavigation(data.page, data.hasMore) { page = it; reload() }
    }

    private fun choose(title: String, labels: List<String>, select: (Int) -> Unit) {
        AlertDialog.Builder(requireContext()).setTitle(title)
            .setItems(labels.toTypedArray()) { _, index -> select(index) }
            .setNegativeButton("Quay lại", null).show()
    }

    private fun <T> receive(result: AuthResult<T>): T? = when (result) {
        is AuthResult.Failure -> { error = result.message; null }
        is AuthResult.Success -> result.data.also { if (it == null) error = AuthRepository.invalidResponse().message }
    }

    private fun remote(block: suspend () -> Unit) {
        if (busy || session.current.role != role) return
        error = null
        success = null
        busy = true
        render()
        job = viewLifecycleOwner.lifecycleScope.launch {
            block()
            busy = false
            render()
        }
    }

    companion object {
        fun forProposal(id: String) = open(proposal = id)

        private fun open(request: String? = null, partner: String? = null, proposal: String? = null) =
            ReceptionMatchmakingFragment().apply {
                arguments = Bundle().apply {
                    putString("request", request)
                    putString("partner", partner)
                    putString("proposal", proposal)
                }
            }
    }
}
