package com.nhom10.appquanlysanbong.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Tag

private interface InvoiceApi {
    @GET("api/reception/bookings/{id}/invoice-draft")
    suspend fun draft(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<ReceptionInvoiceDraft>>

    @POST("api/reception/bookings/{id}/settle")
    suspend fun settle(@Tag authenticated: AuthenticatedCall, @Path("id") id: String,
        @Body request: ReceptionSettleRequest): Response<Envelope<IssuedInvoiceDetail>>

    @GET("api/reception/invoices")
    suspend fun receptionInvoices(@Tag authenticated: AuthenticatedCall, @Query("q") query: String?, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<IssuedInvoiceSummary>>>

    @GET("api/reception/invoices/{id}")
    suspend fun receptionDetail(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<IssuedInvoiceDetail>>

    @GET("api/reception/invoices/{id}/payments")
    suspend fun payments(@Tag authenticated: AuthenticatedCall, @Path("id") id: String, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<ReceptionPayment>>>

    @GET("api/customer/invoices")
    suspend fun customerInvoices(@Tag authenticated: AuthenticatedCall, @Query("q") query: String?, @Query("page") page: Int):
        Response<Envelope<ReceptionPage<IssuedInvoiceSummary>>>

    @GET("api/customer/invoices/{id}")
    suspend fun customerDetail(@Tag authenticated: AuthenticatedCall, @Path("id") id: String):
        Response<Envelope<IssuedInvoiceDetail>>
}

internal object InvoiceRepository {
    private val api by lazy { AuthRepository.retrofit.create(InvoiceApi::class.java) }

    suspend fun draft(id: String) = AuthRepository.call { api.draft(AuthenticatedCall(), id) }

    suspend fun settle(id: String, request: ReceptionSettleRequest) =
        AuthRepository.call { api.settle(AuthenticatedCall(), id, request) }

    suspend fun invoices(customer: Boolean, query: String?, page: Int) = AuthRepository.call {
        if (customer) api.customerInvoices(AuthenticatedCall(), query, page)
        else api.receptionInvoices(AuthenticatedCall(), query, page)
    }

    suspend fun detail(customer: Boolean, id: String) = AuthRepository.call {
        if (customer) api.customerDetail(AuthenticatedCall(), id)
        else api.receptionDetail(AuthenticatedCall(), id)
    }

    suspend fun payments(id: String, page: Int) = AuthRepository.call { api.payments(AuthenticatedCall(), id, page) }
}
