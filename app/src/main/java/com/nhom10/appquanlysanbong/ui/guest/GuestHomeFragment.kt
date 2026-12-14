package com.nhom10.appquanlysanbong.ui.guest

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.Court
import com.nhom10.appquanlysanbong.data.Sport
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.ui.common.sportFilters
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.nhom10.appquanlysanbong.data.courts.displayName
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentGuestCourtListBinding
import com.nhom10.appquanlysanbong.databinding.ItemCourtBinding
import com.nhom10.appquanlysanbong.ui.auth.LoginFragment
import com.nhom10.appquanlysanbong.ui.auth.RegisterFragment
import com.nhom10.appquanlysanbong.ui.auth.openActorHome
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.setSportArtwork
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.courts.CourtDetailFragment

/** VL-01. Danh sách sân công khai và bộ lọc môn từ SQL Server. */
class GuestHomeFragment : Fragment(R.layout.fragment_guest_court_list) {
    private var binding: FragmentGuestCourtListBinding? = null
    private val navigator get() = requireActivity() as Navigator
    private var selectedSport: String? = null
    private var sports = emptyList<ReceptionSport>()
    private var courts: List<Court>? = null
    private var courtError: String? = null
    private var sportError: String? = null
    private var request: Job? = null
    private var query = ""

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (SessionStore.current.role != Role.GUEST) {
            openActorHome()
            return
        }
        if (savedInstanceState != null) {
            selectedSport = savedInstanceState.getString("sport")
            query = savedInstanceState.getString("query").orEmpty()
        }

        val screen = FragmentGuestCourtListBinding.bind(view)
        binding = screen
        with(screen) {
            appbar.tvAppbarTitle.setText(R.string.brand_name)
            appbar.btnLogin.isVisible = true
            appbar.btnLogin.setOnClickListener { navigator.navigateTo(LoginFragment()) }
            actions.btnOutline.setOnClickListener { navigator.navigateTo(LoginFragment()) }
            actions.btnPrimary.setText(R.string.register)
            actions.btnPrimary.setOnClickListener { navigator.navigateTo(RegisterFragment()) }

            guestSearch.setText(query)
            guestSearch.doAfterTextChanged {
                query = it?.toString().orEmpty()
                render()
            }
            cardFootball.setOnClickListener {
                selectedSport = Sport.FOOTBALL.code
                render()
            }
        }
        render()
    }

    override fun onResume() {
        super.onResume()
        if (binding == null) return
        request?.cancel()
        courtError = null
        sportError = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            launch {
                when (val result = SportCatalogRepository.sports()) {
                    is AuthResult.Success -> sports = result.data.orEmpty()
                    is AuthResult.Failure -> sportError = result.message
                }
                render()
            }
            launch {
                when (val result = CustomerSocialRepository.getCourts()) {
                    is AuthResult.Success -> courts = result.data.orEmpty()
                    is AuthResult.Failure -> { courts = null; courtError = result.message }
                }
                render()
            }
        }
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    private fun render() {
        val screen = binding ?: return
        val search = query.trim()
        val unfiltered = selectedSport == null && search.isEmpty()
        val visible = courts.orEmpty().filter {
            (selectedSport == null || it.maMon == selectedSport) &&
                (it.displayName.contains(search, ignoreCase = true) || it.id.contains(search, ignoreCase = true))
        }
        screen.sportFilters.sportFilters(sports, selectedSport) {
            selectedSport = it
            render()
        }
        val football = visible.firstOrNull { it.maMon == Sport.FOOTBALL.code }
        screen.cardFootball.isVisible = unfiltered && football != null
        football?.let { screen.tvFootballSport.text = "Sân ${it.tenMon}" }
        val error = courtError ?: sportError
        screen.guestEmpty.isVisible = error != null || visible.isEmpty()
        screen.guestEmpty.text = error ?: if (courts == null) "Đang tải danh sách sân…" else "Chưa tìm thấy sân phù hợp."
        screen.llCourts.removeAllViews()
        visible.filterNot { screen.cardFootball.isVisible && it.maMon == Sport.FOOTBALL.code }
            .forEach { court -> screen.llCourts.addView(courtCard(screen, court)) }
    }

    private fun courtCard(screen: FragmentGuestCourtListBinding, court: Court): View =
        ItemCourtBinding.inflate(layoutInflater, screen.llCourts, false).apply {
            ivCourtArt.setSportArtwork(court.maMon)
            tvCourtName.text = court.displayName
            tvCourtDesc.text = court.description
            tvCourtPrice.text = court.priceFrom
            tvCourtStatus.setText(if (court.available) R.string.status_available else R.string.status_in_use)
            tvCourtStatus.statusBadge(if (court.available) Tone.SUCCESS else Tone.NEUTRAL)
            root.setOnClickListener { navigator.navigateTo(CourtDetailFragment.newInstance(court.id)) }
        }.root

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("sport", selectedSport)
        outState.putString("query", query)
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
