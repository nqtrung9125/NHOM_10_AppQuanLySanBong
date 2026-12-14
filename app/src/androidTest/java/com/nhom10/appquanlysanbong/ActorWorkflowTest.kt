package com.nhom10.appquanlysanbong

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nhom10.appquanlysanbong.data.Sport
import com.nhom10.appquanlysanbong.data.booking.BookingRepository
import com.nhom10.appquanlysanbong.data.booking.BookingRules
import com.nhom10.appquanlysanbong.data.booking.DepositMethod
import com.nhom10.appquanlysanbong.data.booking.ReservationState
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.data.courts.CourtCatalog
import com.nhom10.appquanlysanbong.data.courts.toEdit
import com.nhom10.appquanlysanbong.data.matchmaking.MatchRequestState
import com.nhom10.appquanlysanbong.data.matchmaking.MatchmakingRepository
import com.nhom10.appquanlysanbong.data.local.demoCustomers
import com.nhom10.appquanlysanbong.data.session.Actor
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ActorWorkflowTest {
    private val device = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefix = "test_${UUID.randomUUID()}"
    private val prefNames = mutableSetOf<String>()
    private val context = object : ContextWrapper(device) {
        override fun getSharedPreferences(name: String, mode: Int) =
            super.getSharedPreferences("${prefix}_$name".also { prefNames += it }, mode)
    }
    private val session = SessionStore
    private var now = ScheduleDays.startMillis("2026-11-20", 9)
    private val bookings = BookingRepository(context) { now }
    private val catalog = CourtCatalog(context)
    private val friday = "2026-11-20"
    private val saturday = "2026-11-21"

    @Before
    fun clearSession() = session.signOut()

    @After
    fun removeIsolatedData() {
        session.signOut()
        prefNames.forEach { device.deleteSharedPreferences(it) }
    }

    @Test
    fun staffExamplesKeepExistingReservationsAndSharedUpdates() {
        assertThrows(IllegalArgumentException::class.java) { bookings.ensureStaffExamples() }
        signIn(Role.CUSTOMER)
        now -= 60_000
        val alreadyBooked = bookings.hold("A1", friday, 9, 10)
        bookings.payDeposit(alreadyBooked.id)
        now += 60_000

        signIn(Role.RECEPTION)
        bookings.ensureStaffExamples()
        val initial = bookings.operations()
        assertTrue(initial.any { it.id == alreadyBooked.id && it.state == ReservationState.PAID })
        val inUse = initial.single { it.state == ReservationState.CHECKED_IN }
        assertNotEquals(alreadyBooked.courtId, inUse.courtId)

        val matchmaking = MatchmakingRepository(context)
        matchmaking.ensureStaffExamples()
        val request = matchmaking.requests().first()
        matchmaking.propose(request.id, "Đánh đôi lúc 18:00")

        signIn(Role.MANAGER)
        bookings.ensureStaffExamples()
        matchmaking.ensureStaffExamples()
        val updated = bookings.operations()
        assertEquals(initial.map { it.id }, updated.map { it.id })
        assertEquals(ReservationState.CHECKED_IN, updated.single { it.id == inUse.id }.state)
        val refundRequest = updated.single { it.state == ReservationState.REFUND_REQUESTED }
        assertEquals(ReservationState.REFUNDED, bookings.refund(refundRequest.id).state)
        assertEquals(MatchRequestState.PROPOSED, matchmaking.requests().single { it.id == request.id }.state)
        assertEquals(2, matchmaking.requests().size)
    }

    @Test
    fun guestCanReadButOnlyReceptionAndCustomerCanHold() {
        assertEquals(Role.GUEST, session.current.role)
        assertTrue(bookings.isFree("D2", friday, 18, 19))
        assertThrows(IllegalArgumentException::class.java) { bookings.hold("D2", friday, 18, 19) }
        val customer = demoCustomers.first()
        signIn(Role.RECEPTION)
        val hold = bookings.hold("D2", friday, 18, 19, customer)
        assertEquals(800_000, hold.total)
        assertEquals(240_000, hold.deposit)
        assertFalse(bookings.isFree("D2", friday, 18, 19))
        assertFalse(18 in bookings.availableHours("D2", friday))
        assertTrue(bookings.isFree("D2", friday, 19, 20))
        signIn(Role.CUSTOMER)
        assertEquals(hold.id, BookingRepository(context) { now }.mine().single().id)
        assertThrows(IllegalArgumentException::class.java) { bookings.hold("D2", friday, 18, 19) }
        bookings.payDeposit(hold.id, DepositMethod.TRANSFER)
        signIn(Role.RECEPTION)
        val receipt = BookingRepository(context) { now }.operations().single { it.id == hold.id }
        assertEquals("SAN_7A", receipt.courtId)
        assertEquals(DepositMethod.TRANSFER, receipt.depositMethod)
        assertEquals(ReservationState.PAID, receipt.state)
    }
    @Test
    fun expiredHoldAndRefundReleaseSlot() {
        signIn(Role.CUSTOMER)
        val hold = bookings.hold("B1", saturday, 18, 19)
        now += 15 * 60_000L
        assertTrue(bookings.isFree("B1", saturday, 18, 19))
        assertEquals(ReservationState.EXPIRED, bookings.mine().single().state)
        assertThrows(IllegalArgumentException::class.java) { bookings.payDeposit(hold.id) }
        val rebook = bookings.hold("B1", saturday, 18, 19)
        bookings.payDeposit(rebook.id)
        assertEquals(ReservationState.REFUND_REQUESTED, bookings.cancel(rebook.id).state)
        assertThrows(IllegalArgumentException::class.java) { bookings.refund(rebook.id) }
        signIn(Role.MANAGER)
        assertEquals(ReservationState.REFUNDED, bookings.refund(rebook.id).state)
        assertTrue(bookings.isFree("B1", saturday, 18, 19))
    }
    @Test
    fun passTransfersExistingSlotToAnotherCustomer() {
        signIn(Role.CUSTOMER)
        val hold = bookings.hold("A1", saturday, 18, 19)
        val paid = bookings.payDeposit(hold.id)
        bookings.postPass(paid.id, paid.deposit)
        assertThrows(IllegalArgumentException::class.java) { bookings.takePass(paid.id) }
        val buyer = demoCustomers[1]
        session.establish("test-session", buyer, 7200)
        assertThrows(IllegalArgumentException::class.java) { bookings.cancel(paid.id) }
        val received = bookings.takePass(paid.id)
        assertEquals(paid.id, received.id)
        assertEquals(buyer.id, bookings.mine().single().ownerId)
        assertTrue(bookings.market().isEmpty())
        assertFalse(bookings.isFree("A1", saturday, 18, 19))
        signIn(Role.CUSTOMER)
        assertEquals(ReservationState.TRANSFERRED, bookings.mine().single().state)
    }
    @Test
    fun courtChangesAndMatchProposalAreShared() {
        signIn(Role.CUSTOMER)
        val court = checkNotNull(catalog.find("D3")).toEdit()
        assertThrows(IllegalArgumentException::class.java) { catalog.save(court) }
        val matchmaking = MatchmakingRepository(context)
        matchmaking.create(Sport.PICKLEBALL, "18h, trình độ trung bình")
        val request = matchmaking.mine().single()
        assertThrows(IllegalArgumentException::class.java) {
            matchmaking.propose(
                request.id,
                "Sân B1"
            )
        }
        signIn(Role.RECEPTION)
        assertEquals(request.id, matchmaking.requests().single().id)
        matchmaking.propose(request.id, "Đội An, sân B1 lúc 18h")
        signIn(Role.CUSTOMER)
        matchmaking.respond(request.id, true)
        assertEquals(MatchRequestState.ACCEPTED, matchmaking.mine().single().state)
        signIn(Role.ADMIN)
        catalog.save(court.copy(day = 950_000, evening = 1_300_000, weekend = 1_500_000))
        val saved = checkNotNull(CourtCatalog(context).find("D3"))
        assertEquals(2_250_000, BookingRules.quote(saved, friday, 15, 17))
        assertEquals(1_500_000, BookingRules.quote(saved, saturday, 17, 18))
        catalog.save(saved.toEdit().copy(active = false))
        assertFalse(bookings.isFree("D3", saturday, 17, 18))
    }
    @Test
    fun sessionUsesServerIdentityAndExpiresWithoutPersisting() {
        val customer = Actor("TK_DB", "Khách mới", Role.CUSTOMER, "0908301234", "KH_DB")
        session.establish("test-session", customer, 7200)
        assertEquals(customer, session.current)
        session.signOut()
        assertEquals(Role.GUEST, session.current.role)
        session.establish("test-session", customer, 0)
        assertEquals(Role.GUEST, session.current.role)
        assertTrue(session.reauthentication.value)
    }

    private fun signIn(role: Role) {
        val actor = if (role == Role.CUSTOMER) demoCustomers.first() else Actor(role.name, role.label, role)
        session.establish("test-session", actor, 7200)
    }
}
