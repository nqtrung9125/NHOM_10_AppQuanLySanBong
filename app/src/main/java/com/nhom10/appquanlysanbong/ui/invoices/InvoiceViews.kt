package com.nhom10.appquanlysanbong.ui.invoices

import com.nhom10.appquanlysanbong.data.remote.InvoiceLine
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent
import com.nhom10.appquanlysanbong.ui.common.vnd

internal fun WorkspaceContent.invoiceTotals(
    court: Long, services: Long, products: Long, total: Long, deposit: Long
) {
    valueRow("Tiền sân đã chốt", court.vnd())
    valueRow("Tiền dịch vụ", services.vnd())
    valueRow("Tiền sản phẩm", products.vnd())
    valueRow("Tổng hóa đơn", total.vnd())
    valueRow("Cọc đã thu", deposit.vnd())
}

internal fun WorkspaceContent.invoiceLines(lines: List<InvoiceLine>, title: String = "Dịch vụ và sản phẩm") {
    if (lines.isEmpty()) return
    card(title) {
        lines.forEach { item ->
            heading(item.tenMatHang, size = 14f)
            valueRow("${item.soLuong} ${item.donViTinh} × ${item.donGiaApDung.vnd()}", item.thanhTien.vnd())
        }
    }
}

internal fun String.paymentMethodLabel(): String = when (this) {
    "TIEN_MAT" -> "Tiền mặt"
    "NGAN_HANG" -> "Chuyển khoản"
    "VI_DIEN_TU" -> "Ví điện tử"
    else -> this
}
