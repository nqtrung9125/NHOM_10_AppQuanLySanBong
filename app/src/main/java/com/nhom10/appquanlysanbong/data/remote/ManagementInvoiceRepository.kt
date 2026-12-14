package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Tag

internal class ManagementInvoiceSummary(
    val maHoaDon: String,
    val maDatSan: String,
    val hoTen: String,
    val maSan: String,
    val tenSan: String,
    val tenMon: String,
    val ngayLap: String,
    val ngayPhatHanh: String?,
    val trangThai: String,
    val tongTien: Long?,
    val maNVLap: String?,
    val tenNVLap: String?
)

internal class ManagementInvoiceDetail(
    val invoice: ManagementInvoiceSummary,
    val customer: ReceptionCustomer,
    val batDauDat: String,
    val ketThucDat: String,
    val trangThaiPhieu: String,
    val tienSan: Long,
    val tienDichVu: Long?,
    val tienSanPham: Long?,
    val tienCocDaThu: Long,
    val tienTatToan: Long,
    val tienCocDaHoan: Long,
    val conPhaiThu: Long?
)

internal class ManagementPayment(val maHoaDon: String, val maDatSan: String, val payment: ReceptionPayment)

private interface ManagementInvoiceApi {
    @GET("api/management/invoices")
    suspend fun invoices(@Tag auth: AuthenticatedCall, @QueryMap filters: Map<String, String>):
        Response<Envelope<ReceptionPage<ManagementInvoiceSummary>>>

    @GET("api/management/invoices/{id}")
    suspend fun detail(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<ManagementInvoiceDetail>>

    @GET("api/management/invoices/{id}/charges")
    suspend fun charges(@Tag auth: AuthenticatedCall, @Path("id") id: String): Response<Envelope<List<InvoiceLine>>>

    @GET("api/management/invoices/{id}/payments")
    suspend fun invoicePayments(@Tag auth: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<ReceptionPayment>>>

    @GET("api/management/payments")
    suspend fun payments(@Tag auth: AuthenticatedCall, @QueryMap filters: Map<String, String>):
        Response<Envelope<ReceptionPage<ManagementPayment>>>
}

internal object ManagementInvoiceRepository {
    private val api by lazy { AuthRepository.retrofit.create(ManagementInvoiceApi::class.java) }

    suspend fun invoices(q: String, status: String?, from: String?, through: String?,
                         sport: String?, court: String?, page: Int) = AuthRepository.call {
        api.invoices(AuthenticatedCall(), buildMap {
            put("page", page.toString())
            q.trim().takeIf(String::isNotEmpty)?.let { put("q", it) }
            status?.let { put("trangThai", it) }
            from?.let { put("tuNgay", it) }
            through?.let { put("denNgay", it) }
            sport?.let { put("maMon", it) }
            court?.let { put("maSan", it) }
        })
    }

    suspend fun detail(id: String) = AuthRepository.call { api.detail(AuthenticatedCall(), id) }
    suspend fun charges(id: String) = AuthRepository.call { api.charges(AuthenticatedCall(), id) }
    suspend fun invoicePayments(id: String, page: Int) =
        AuthRepository.call { api.invoicePayments(AuthenticatedCall(), id, page) }

    suspend fun payments(q: String, kind: String?, status: String?, page: Int) = AuthRepository.call {
        api.payments(AuthenticatedCall(), buildMap {
            put("page", page.toString())
            q.trim().takeIf(String::isNotEmpty)?.let { put("q", it) }
            kind?.let { put("loaiThanhToan", it) }
            status?.let { put("trangThai", it) }
        })
    }
}
