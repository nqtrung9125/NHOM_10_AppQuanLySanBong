package com.nhom10.appquanlysanbong.ui.reception

import android.content.DialogInterface
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthRepository
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.ReceptionChargeLine
import com.nhom10.appquanlysanbong.data.remote.ReceptionCharges
import com.nhom10.appquanlysanbong.data.remote.ReceptionPage
import com.nhom10.appquanlysanbong.data.remote.ReceptionProductGroup
import com.nhom10.appquanlysanbong.data.remote.ReceptionRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.WorkspaceFragment
import com.nhom10.appquanlysanbong.ui.common.filters
import com.nhom10.appquanlysanbong.ui.common.recordCard
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal class ReceptionChargesFragment : WorkspaceFragment() {
    override val title = "Dịch vụ và sản phẩm"
    override val role = Role.RECEPTION
    private val id get() = requireArguments().getString("booking_id").orEmpty()

    private enum class Page(val label: String) {
        LINES("Đã ghi"), SERVICES("Dịch vụ"), PRODUCTS("Sản phẩm")
    }

    private var page = Page.LINES
    private var search = ""
    private var group: String? = null
    private var groupName: String? = null
    private var groups = emptyList<ReceptionProductGroup>()
    private var catalogPage = 1

    private var snapshot: ReceptionCharges? = null
    private var busy: String? = null
    private var error: String? = null
    private var savedMessage: String? = null
    private var writing = false
    private var request: Job? = null
    private var catalogRequest: Job? = null
    private var results: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = savedInstanceState ?: return
        page = Page.entries.firstOrNull { it.name == saved.getString("charge_page") } ?: Page.LINES
        search = saved.getString("charge_search").orEmpty()
        group = saved.getString("charge_group")
        groupName = saved.getString("charge_group_name")
        catalogPage = saved.getInt("catalog_page", 1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("charge_page", page.name)
        outState.putString("charge_search", search)
        outState.putString("charge_group", group)
        outState.putString("charge_group_name", groupName)
        outState.putInt("catalog_page", catalogPage)
    }

    override fun onResume() {
        super.onResume()
        if (!writing) reload()
    }

    override fun onPause() {
        catalogRequest?.cancel()
        if (!writing) {
            request?.cancel()
            busy = null
        }
        super.onPause()
    }

    override fun onDestroyView() {
        results = null
        super.onDestroyView()
    }

    override fun WorkspaceContent.content() {
        results = null
        busy?.let {
            emptyState(it)
            return
        }
        error?.let { notice(it, Tone.DANGER) }
        savedMessage?.let { notice(it, Tone.SUCCESS) }
        button("Tải lại chi phí") { reload() }
        val data = snapshot ?: return
        card("Chi phí phiếu ${data.maDatSan}") {
            valueRow("Hóa đơn", data.maHoaDon)
            valueRow("Trạng thái hóa đơn", when (data.trangThaiHoaDon) {
                "NHAP" -> "Nháp"
                "DA_LAP" -> "Đã phát hành"
                "DA_HUY" -> "Đã hủy"
                else -> data.trangThaiHoaDon
            })
            valueRow("Tiền sân", data.tienSan.vnd())
            valueRow("Dịch vụ", data.tienDichVu.vnd())
            valueRow("Sản phẩm", data.tienSanPham.vnd())
            valueRow("Tổng phát sinh", data.tongPhatSinh.vnd())
            valueRow("Tổng chi phí", data.tongChiPhi.vnd(), emphasized = true)
        }
        if (!data.coTheSua)
            notice("Có thể xem chi phí. Chỉ sửa hóa đơn nháp khi phiếu đang sử dụng.", Tone.INFO)
        filters(requireContext(), Page.entries.map { it.label }, page.ordinal) {
            if (it != page.ordinal) {
                page = Page.entries[it]
                search = ""
                catalogPage = 1
                renderAndSearch()
            }
        }
        if (page == Page.LINES) showLines(data) else showCatalog()
    }

    private fun WorkspaceContent.showLines(data: ReceptionCharges) {
        if (data.lines.isEmpty()) emptyState("Phiếu chưa ghi nhận dịch vụ hoặc sản phẩm.")
        data.lines.forEach { line ->
            val product = line.loai == "SAN_PHAM"
            recordCard(requireContext(), line.tenMatHang, if (product) "Sản phẩm" else "Dịch vụ", Tone.INFO) {
                valueRow("Mã", line.maMatHang)
                valueRow("Số lượng", "${line.soLuong} ${line.donViTinh}")
                valueRow("Đơn giá áp dụng", line.donGiaApDung.vnd())
                valueRow("Thành tiền", line.thanhTien.vnd(), emphasized = true)
                line.soLuongTon?.let { valueRow("Tồn kho hiện tại", it.toString()) }
                if (data.coTheSua) {
                    button("Sửa số lượng") {
                        val maximum = line.soLuongTon?.let {
                            (line.soLuong.toLong() + it).coerceAtMost(MAX_LINE_QUANTITY.toLong()).toInt()
                        } ?: MAX_LINE_QUANTITY
                        quantityDialog("Số lượng mới của ${line.tenMatHang}", line.soLuong, maximum, line.donGiaApDung) { amount ->
                            updateLine(line, amount)
                        }
                    }
                    button("Xóa dòng") {
                        val message = if (product) "Xóa ${line.tenMatHang} và hoàn ${line.soLuong} ${line.donViTinh} vào kho?"
                            else "Xóa ${line.tenMatHang} khỏi phiếu này?"
                        confirm("Xóa dòng chi phí", message) {
                            removeLine(line)
                        }
                    }
                }
            }
        }
    }

    private fun WorkspaceContent.showCatalog() {
        val context = requireContext()
        val product = page == Page.PRODUCTS
        receptionLookup(context, search, if (product) "Tên hoặc mã sản phẩm" else "Tên hoặc mã dịch vụ",
            onChange = {
                search = it
                catalogPage = 1
                loadCatalog(waitMillis = 350)
            },
            submit = {
                search = it
                catalogPage = 1
                loadCatalog()
            }
        )
        if (product) button(groupName ?: "Mọi nhóm dịch vụ") { chooseGroup() }

        val panel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        results = panel
        add(panel)
    }

    private fun chooseGroup() {
        val choices = groups
        AlertDialog.Builder(requireContext()).setTitle("Lọc sản phẩm theo nhóm")
            .setItems((listOf("Mọi nhóm dịch vụ") + choices.map { it.tenDV }).toTypedArray()) { _, index ->
                val chosen = choices.getOrNull(index - 1)
                group = chosen?.maDV
                groupName = chosen?.tenDV
                catalogPage = 1
                renderAndSearch()
            }.show()
    }

    private fun renderAndSearch() {
        render()
        loadCatalog()
    }

    private fun loadCatalog(waitMillis: Long = 0) {
        catalogRequest?.cancel()
        val panel = results ?: return
        val target = page
        val keyword = search.trim().takeIf(String::isNotEmpty)
        val selectedGroup = group
        val requestedPage = catalogPage
        panel.removeAllViews()
        WorkspaceContent(panel).emptyState("Đang tải danh mục…")
        catalogRequest = viewLifecycleOwner.lifecycleScope.launch {
            if (waitMillis > 0) delay(waitMillis)
            if (target == Page.SERVICES) {
                val result = ReceptionRepository.services(keyword, requestedPage)
                showCatalogResult(panel, result) { data ->
                    catalogRows(data, "Chưa có dịch vụ phù hợp.") { service ->
                        recordCard(panel.context, service.tenDV, service.maDV, Tone.INFO) {
                            valueRow("Đơn vị", service.donViTinh)
                            valueRow("Đơn giá hiện tại", service.donGiaHienTai.vnd())
                            if (service.donGiaHienTai == 0L) {
                                button("Xem sản phẩm trong nhóm") {
                                    group = service.maDV
                                    groupName = service.tenDV
                                    page = Page.PRODUCTS
                                    search = ""
                                    catalogPage = 1
                                    renderAndSearch()
                                }
                            } else if (snapshot?.coTheSua == true) {
                                val line = recordedLine("DICH_VU", service.maDV)
                                val price = line?.donGiaApDung ?: service.donGiaHienTai
                                val current = line?.soLuong ?: 0
                                val maximum = MAX_LINE_QUANTITY - current
                                if (line != null) valueRow("Đơn giá dòng đã ghi", price.vnd())
                                if (maximum > 0) button("Thêm dịch vụ", primary = true) {
                                    quantityDialog("Thêm ${service.tenDV}", 1, maximum, price) {
                                        addItem(product = false, code = service.maDV, amount = it, current = current)
                                    }
                                } else paragraph("Dòng dịch vụ đã đạt giới hạn số lượng.")
                            }
                        }
                    }
                }
            } else if (target == Page.PRODUCTS) {
                val result = ReceptionRepository.products(keyword, selectedGroup, requestedPage)
                showCatalogResult(panel, result) { data ->
                    groups = data.groups
                    catalogRows(data.page, "Chưa có sản phẩm phù hợp.") { product ->
                        val hasStock = product.soLuongTon > 0
                        recordCard(panel.context, product.tenSP, product.maSP, if (hasStock) Tone.INFO else Tone.WARNING) {
                            valueRow("Nhóm dịch vụ", product.tenDV)
                            valueRow("Đơn vị", product.donViTinh)
                            valueRow("Đơn giá hiện tại", product.donGiaHienTai.vnd())
                            valueRow("Tồn kho", product.soLuongTon.toString())
                            if (snapshot?.coTheSua == true) {
                                val line = recordedLine("SAN_PHAM", product.maSP)
                                val price = line?.donGiaApDung ?: product.donGiaHienTai
                                val current = line?.soLuong ?: 0
                                val maximum = minOf(product.soLuongTon, MAX_LINE_QUANTITY - current)
                                if (line != null) valueRow("Đơn giá dòng đã ghi", price.vnd())
                                if (maximum > 0) button("Thêm sản phẩm", primary = true) {
                                    quantityDialog("Thêm ${product.tenSP}", 1, maximum, price) {
                                        addItem(product = true, code = product.maSP, amount = it, current = current)
                                    }
                                } else if (hasStock) paragraph("Dòng sản phẩm đã đạt giới hạn số lượng.")
                                else paragraph("Sản phẩm đã hết hàng.")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun <T> showCatalogResult(panel: LinearLayout, result: AuthResult<T>, content: WorkspaceContent.(T) -> Unit) {
        if (results !== panel) return
        panel.removeAllViews()
        WorkspaceContent(panel).apply {
            val data = (result as? AuthResult.Success<T>)?.data
            if (data != null) content(data) else {
                val message = (result as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message
                notice(message, Tone.DANGER)
                button("Thử lại danh mục") { loadCatalog() }
            }
        }
    }

    private fun <T> WorkspaceContent.catalogRows(data: ReceptionPage<T>, emptyMessage: String,
        content: WorkspaceContent.(T) -> Unit) {
        if (data.items.isEmpty()) emptyState(emptyMessage)
        data.items.forEach { content(it) }
        receptionPageNavigation(data.page, data.hasMore) {
            catalogPage = it
            loadCatalog()
        }
    }

    private fun quantityDialog(title: String, initial: Int, maximum: Int, unitPrice: Long, submit: (Int) -> Unit) {
        val context = requireContext()
        val input = AppCompatEditText(context).apply {
            hint = "Số lượng"
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(5))
            setSingleLine()
            setText(initial.toString())
            selectAll()
        }
        val estimate = AppCompatTextView(context).apply {
            textSize = 14f
            accessibilityLiveRegion = android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        fun showEstimate(value: CharSequence?) {
            val quantity = value?.toString()?.toIntOrNull()?.takeIf { it in 1..maximum }
            val subtotal = quantity?.let { (it * unitPrice).vnd() } ?: "—"
            estimate.text = "Đơn giá dự kiến ${unitPrice.vnd()}\nThành tiền tạm tính $subtotal"
        }
        showEstimate(input.text)
        input.doAfterTextChanged { showEstimate(it) }
        val padding = (24 * context.resources.displayMetrics.density).roundToInt()
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(padding, 0, padding, 0)
            addView(input, LinearLayout.LayoutParams(-1, -2))
            addView(estimate, LinearLayout.LayoutParams(-1, -2))
        }
        val dialog = AlertDialog.Builder(context).setTitle(title).setView(content)
            .setNegativeButton("Quay lại", null).setPositiveButton("Lưu", null).create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val amount = input.text?.toString()?.toIntOrNull()
                if (amount == null || amount !in 1..maximum) {
                    input.error = "Nhập số lượng từ 1 đến $maximum."
                    return@setOnClickListener
                }
                dialog.dismiss()
                submit(amount)
            }
        }
        dialog.show()
    }

    private fun recordedLine(kind: String, code: String) =
        snapshot?.lines?.firstOrNull { it.loai == kind && it.maMatHang == code }

    private fun addItem(product: Boolean, code: String, amount: Int, current: Int) {
        mutate("Đang ghi chi phí…") {
            if (product) ReceptionRepository.addProduct(id, code, amount, current)
            else ReceptionRepository.addService(id, code, amount, current)
        }
    }

    private fun updateLine(line: ReceptionChargeLine, amount: Int) {
        mutate("Đang lưu số lượng…") {
            if (line.loai == "SAN_PHAM")
                ReceptionRepository.setProduct(id, line.maMatHang, amount, line.soLuong)
            else ReceptionRepository.setService(id, line.maMatHang, amount, line.soLuong)
        }
    }

    private fun removeLine(line: ReceptionChargeLine) {
        mutate("Đang xóa dòng chi phí…") {
            if (line.loai == "SAN_PHAM") ReceptionRepository.removeProduct(id, line.maMatHang, line.soLuong)
            else ReceptionRepository.removeService(id, line.maMatHang, line.soLuong)
        }
    }

    private fun reload() = submit("Đang tải chi phí…", mutation = false) { ReceptionRepository.charges(id) }

    private fun mutate(message: String, call: suspend () -> AuthResult<ReceptionCharges>) {
        if (snapshot?.coTheSua != true) return
        submit(message, mutation = true, call = call)
    }

    private fun submit(message: String, mutation: Boolean, call: suspend () -> AuthResult<ReceptionCharges>) {
        if (busy != null || session.current.role != role) return
        catalogRequest?.cancel()
        busy = message
        writing = mutation
        snapshot = null
        error = null
        savedMessage = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val result = call()
                val success = result as? AuthResult.Success<ReceptionCharges>
                snapshot = success?.data
                if (snapshot == null) {
                    error = (result as? AuthResult.Failure)?.message ?: AuthRepository.invalidResponse().message
                    // Đọc lại số lượng sau xung đột hoặc khi chưa biết thao tác đã đến Backend hay chưa.
                    if (mutation) snapshot = (ReceptionRepository.charges(id) as? AuthResult.Success<ReceptionCharges>)?.data
                } else if (mutation) {
                    savedMessage = success?.message ?: "Đã cập nhật chi phí."
                }
            } finally {
                busy = null
                writing = false
            }
            renderAndSearch()
        }
    }

    companion object {
        private const val MAX_LINE_QUANTITY = 32767

        fun forBooking(id: String) = ReceptionChargesFragment().apply {
            arguments = Bundle().apply { putString("booking_id", id) }
        }
    }
}
