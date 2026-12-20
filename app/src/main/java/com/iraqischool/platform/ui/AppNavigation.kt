package com.iraqischool.platform.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.iraqischool.platform.ui.screens.AcceptInviteScreen
import com.iraqischool.platform.ui.screens.CreateSchoolScreen
import com.iraqischool.platform.ui.screens.ManageInvitesScreen
import com.iraqischool.platform.ui.screens.RoleHomeScreen
import com.iraqischool.platform.ui.screens.SchoolSelectorScreen
import com.iraqischool.platform.ui.screens.SessionRecoveryScreen
import com.iraqischool.platform.ui.screens.WelcomeSignInScreen

@Composable
fun IraqiSchoolAppNav(viewModel: MainViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val navController = rememberNavController()

  if (uiState.isBootstrapping) {
    Surface(
      color = MaterialTheme.colorScheme.background,
      modifier = Modifier.fillMaxSize(),
    ) {
      Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    }
    return
  }

  // Authoritative root state routing (never lets unauthorized state linger on sub-screens).
  val requiredRootRoute = when {
    uiState.sessionMetadata.wipePending -> AppRoutes.ROUTE_SESSION_RECOVERY
    uiState.identity == null -> AppRoutes.ROUTE_WELCOME
    uiState.activeSchoolSession == null -> AppRoutes.ROUTE_SCHOOL_SELECTOR
    else -> AppRoutes.ROUTE_ROLE_HOME
  }

  LaunchedEffect(requiredRootRoute) {
    val currentRoute = navController.currentDestination?.route
    val isOnboardingSubRoute = currentRoute in setOf(
      AppRoutes.ROUTE_CREATE_SCHOOL,
      AppRoutes.ROUTE_ACCEPT_INVITE,
    )
    val isSchoolSubRoute = currentRoute == AppRoutes.ROUTE_MANAGE_INVITES

    val shouldRedirect = when (requiredRootRoute) {
      AppRoutes.ROUTE_SESSION_RECOVERY,
      AppRoutes.ROUTE_WELCOME -> currentRoute != requiredRootRoute
      AppRoutes.ROUTE_SCHOOL_SELECTOR ->
        currentRoute != requiredRootRoute && !isOnboardingSubRoute
      AppRoutes.ROUTE_ROLE_HOME ->
        currentRoute != requiredRootRoute && !isSchoolSubRoute
      else -> false
    }

    if (shouldRedirect) {
      navController.navigate(requiredRootRoute) {
        popUpTo(0) { inclusive = true }
        launchSingleTop = true
      }
    }
  }

  NavHost(
    navController = navController,
    startDestination = requiredRootRoute,
  ) {
    composable(AppRoutes.ROUTE_SESSION_RECOVERY) {
      SessionRecoveryScreen(
        isRecovering = uiState.isRecoveringWipe,
        banner = uiState.banner,
        onRunRecoveryClick = { viewModel.runWipePendingRecovery(context) },
      )
    }

    composable(AppRoutes.ROUTE_WELCOME) {
      WelcomeSignInScreen(
        isSigningIn = uiState.isSigningIn,
        sharedDeviceMode = uiState.sessionMetadata.sharedDeviceMode,
        banner = uiState.banner,
        onSignInClick = { viewModel.signInWithGoogle(context) },
        onDismissBanner = viewModel::dismissBanner,
      )
    }

    composable(AppRoutes.ROUTE_SCHOOL_SELECTOR) {
      val identity = uiState.identity ?: return@composable
      SchoolSelectorScreen(
        identity = identity,
        discoveryLinks = uiState.discoveryLinks,
        isLoadingSchools = uiState.isLoadingSchools,
        isVerifyingMembership = uiState.isVerifyingMembership,
        isSigningOut = uiState.isSigningOut,
        manualSchoolIdInput = uiState.manualSchoolIdInput,
        banner = uiState.banner,
        onRefreshClick = viewModel::refreshSchoolDiscoveryLinks,
        onSelectSchoolClick = { schoolId -> viewModel.selectAndVerifySchool(context, schoolId) },
        onManualSchoolIdChange = viewModel::updateManualSchoolId,
        onCreateSchoolClick = { navController.navigate(AppRoutes.ROUTE_CREATE_SCHOOL) },
        onAcceptInviteClick = { navController.navigate(AppRoutes.ROUTE_ACCEPT_INVITE) },
        onSignOutClick = { viewModel.signOut(context) },
        onDismissBanner = viewModel::dismissBanner,
      )
    }

    composable(AppRoutes.ROUTE_CREATE_SCHOOL) {
      val identity = uiState.identity ?: return@composable
      CreateSchoolScreen(
        form = uiState.createSchoolForm,
        verifiedEmail = identity.normalizedEmail,
        onBackClick = { navController.popBackStack() },
        onGrantIdChange = viewModel::updateGrantIdInput,
        onVerifyGrantClick = viewModel::verifyPilotGrant,
        onSchoolNameChange = viewModel::updateSchoolNameInput,
        onGovernorateChange = viewModel::updateGovernorateInput,
        onDistrictChange = viewModel::updateDistrictInput,
        onStageTypeChange = viewModel::updateStageTypeInput,
        onSubmitClick = {
          viewModel.submitCreateSchool {
            navController.navigate(AppRoutes.ROUTE_ROLE_HOME) {
              popUpTo(0) { inclusive = true }
              launchSingleTop = true
            }
          }
        },
      )
    }

    composable(AppRoutes.ROUTE_ACCEPT_INVITE) {
      val identity = uiState.identity ?: return@composable
      AcceptInviteScreen(
        form = uiState.acceptInviteForm,
        verifiedEmail = identity.normalizedEmail,
        onBackClick = { navController.popBackStack() },
        onSchoolIdChange = viewModel::updateAcceptInviteSchoolId,
        onInviteCodeChange = viewModel::updateAcceptInviteCode,
        onVerifyClick = viewModel::verifyInvite,
        onRedeemClick = {
          viewModel.redeemVerifiedInvite {
            navController.navigate(AppRoutes.ROUTE_ROLE_HOME) {
              popUpTo(0) { inclusive = true }
              launchSingleTop = true
            }
          }
        },
      )
    }

    composable(AppRoutes.ROUTE_ROLE_HOME) {
      val session = uiState.activeSchoolSession ?: return@composable
      RoleHomeScreen(
        session = session,
        sessionMetadata = uiState.sessionMetadata,
        isUpdatingTechAdminGate = uiState.isUpdatingTechAdminGate,
        isSigningOut = uiState.isSigningOut,
        banner = uiState.banner,
        onManageInvitesClick = {
          viewModel.loadSchoolInvites()
          navController.navigate(AppRoutes.ROUTE_MANAGE_INVITES)
        },
        onSwitchSchoolClick = viewModel::leaveActiveSchoolToSelector,
        onToggleTechAdminInvites = viewModel::toggleAllowTechAdminInvites,
        onSignOutClick = { viewModel.signOut(context) },
        onDismissBanner = viewModel::dismissBanner,
      )
    }

    composable(AppRoutes.ROUTE_MANAGE_INVITES) {
      val session = uiState.activeSchoolSession ?: return@composable
      ManageInvitesScreen(
        session = session,
        state = uiState.manageInvites,
        allowedRoles = viewModel.allowedInviteRolesFor(session),
        banner = uiState.banner,
        onBackClick = { navController.popBackStack() },
        onRefreshClick = viewModel::loadSchoolInvites,
        onTargetEmailChange = viewModel::updateInviteTargetEmail,
        onRoleSelected = viewModel::updateInviteRole,
        onExpiryDaysChange = viewModel::updateInviteExpiryDays,
        onCreateInviteClick = viewModel::createInvite,
        onRevokeInviteClick = viewModel::revokeInvite,
        onDismissBanner = viewModel::dismissBanner,
        onDismissCreatedCode = viewModel::dismissLastCreatedInvite,
      )
    }
  }
}
