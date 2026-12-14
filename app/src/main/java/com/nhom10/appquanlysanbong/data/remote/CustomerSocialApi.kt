package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

internal class CourtPriceTierDto(
    val loaiNgay: String,
    val label: String,
    val gioBatDau: String,
    val gioKetThuc: String,
    val donGiaGio: Double
)

internal class CourtDetailDto(
    val maSan: String,
    val tenSan: String,
    val maMon: String,
    val tenMon: String,
    val tenLoaiSan: String,
    val soNguoiToiDa: Int,
    val diaChi: String?,
    val moTa: String?,
    val trangThaiVanHanh: String,
    val bangGia: List<CourtPriceTierDto>,
    val maLoaiSan: String,
    val soNguoiMoiBen: Int,
    val kichThuoc: String?
)

internal class CourtAvailabilityDto(
    val maSan: String,
    val ngay: String,
    val bookedHours: List<Int>,
    val acceptsBooking: Boolean
)

internal class CustomerProfileDto(
    val maTaiKhoan: String,
    val maKH: String,
    val hoTen: String,
    val soDienThoai: String,
    val email: String?,
    val diaChi: String?,
    val soCCCDMasked: String?,
    val trangThaiVNeID: String,
    val trinhDo: String,
    val totalBookings: Int,
    val upcomingBookings: Int,
    val matchedCount: Int,
    val unreadNotifications: Int
)

internal class UpdateCustomerProfileRequestDto(
    val hoTen: String?,
    val email: String?,
    val diaChi: String?,
    val soCCCD: String?,
    val trinhDo: String?
)

internal class OpenMatchItemDto(
    val maTran: String,
    val maDatSan: String?,
    val maSan: String,
    val tenSan: String,
    val maMon: String,
    val tenMon: String,
    val loaiTran: String,
    val trinhDo: String,
    val soNguoiHienTai: Int,
    val soNguoiToiDa: Int,
    val tienSan: Double,
    val tienMoiNguoi: Double,
    val hienThiGanDay: Boolean,
    val khoangCachKm: Double,
    val batDau: String,
    val ketThuc: String,
    val trangThai: String,
    val daThamGia: Boolean,
    val laChuTran: Boolean
)

internal class CreateOpenMatchRequestDto(
    val maDatSan: String?,
    val maSan: String?,
    val loaiTran: String,
    val soNguoiCanThem: Int,
    val trinhDo: String,
    val hienThiGanDay: Boolean
)

internal class SplitBillMemberDto(
    val maChiTiet: String,
    val tenHienThi: String,
    val chuCaiDau: String,
    val mauAvatar: String,
    val daThanhToan: Boolean,
    val laBanThan: Boolean,
    val thoiDiemThanhToan: String?,
    val lanNhacCuoi: String?
)

internal class SplitBillDto(
    val maChiaTien: String,
    val maDatSan: String?,
    val tieuDe: String,
    val tongTien: Double,
    val tongSoNguoi: Int,
    val tienMoiNguoi: Double,
    val daThu: Double,
    val soNguoiDaTra: Int,
    val linkThanhToan: String?,
    val thanhViens: List<SplitBillMemberDto>
)

internal interface CustomerSocialApi {
    @GET("api/customer/courts")
    suspend fun getCourts(): Response<Envelope<List<CourtDetailDto>>>

    @GET("api/customer/courts/{id}")
    suspend fun getCourt(@Path("id") id: String): Response<Envelope<CourtDetailDto>>

    @GET("api/customer/courts/{id}/availability")
    suspend fun getAvailability(
        @Path("id") courtId: String,
        @Query("date") date: String
    ): Response<Envelope<CourtAvailabilityDto>>

    @GET("api/customer/profile")
    suspend fun getProfile(@Tag auth: AuthenticatedCall): Response<Envelope<CustomerProfileDto>>

    @PUT("api/customer/profile")
    suspend fun updateProfile(
        @Tag auth: AuthenticatedCall,
        @Body body: UpdateCustomerProfileRequestDto
    ): Response<Envelope<CustomerProfileDto>>

    @GET("api/customer/matches")
    suspend fun getMatches(
        @Tag auth: AuthenticatedCall?,
        @Query("mode") mode: String? = null,
        @Query("maMon") sport: String? = null,
        @Query("todayOnly") todayOnly: Boolean = false
    ): Response<Envelope<List<OpenMatchItemDto>>>

    @POST("api/customer/matches")
    suspend fun createMatch(
        @Tag auth: AuthenticatedCall,
        @Body body: CreateOpenMatchRequestDto
    ): Response<Envelope<OpenMatchItemDto>>

    @POST("api/customer/matches/{id}/join")
    suspend fun joinMatch(
        @Tag auth: AuthenticatedCall,
        @Path("id") matchId: String
    ): Response<Envelope<OpenMatchItemDto>>

    @GET("api/customer/split-bills")
    suspend fun getSplitBills(@Tag auth: AuthenticatedCall): Response<Envelope<List<SplitBillDto>>>

    @POST("api/customer/split-bills/{id}/members/{memberId}/remind")
    suspend fun remindMember(
        @Tag auth: AuthenticatedCall,
        @Path("id") billId: String,
        @Path("memberId") memberId: String
    ): Response<Envelope<SplitBillDto>>
}
