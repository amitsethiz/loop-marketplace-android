package com.loop.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.loop.app.domain.model.Condition
import com.loop.app.domain.model.Currency
import com.loop.app.domain.model.DeliveryFilter
import com.loop.app.domain.model.DistanceUnit
import com.loop.app.domain.model.GeoPoint
import com.loop.app.domain.model.Product
import java.io.File

@Composable
fun LoopApp(viewModel: LoopViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val pendingPostPhotoUri = remember { mutableStateOf<Uri?>(null) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val wasGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (wasGranted) {
            requestCurrentLocation(
                context = context,
                onLocationResolved = { location ->
                    viewModel.updateCurrentLocation(location.latitude, location.longitude)
                },
                onUnavailable = {
                    viewModel.clearCurrentLocation()
                    Toast.makeText(context, "Live location unavailable. Using approximate saved distances.", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            viewModel.clearCurrentLocation()
            Toast.makeText(context, "Location permission denied. Showing approximate saved distances.", Toast.LENGTH_SHORT).show()
        }
    }
    val postPhotoCamera = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { wasCaptured ->
        val capturedUri = pendingPostPhotoUri.value
        if (wasCaptured && capturedUri != null) {
            viewModel.addPostPhoto(capturedUri.toString())
        } else if (capturedUri != null) {
            deleteCapturedImage(context, capturedUri)
            Toast.makeText(context, "Camera capture was cancelled.", Toast.LENGTH_SHORT).show()
        }
        pendingPostPhotoUri.value = null
    }
    val messageImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            persistImageReadPermission(context, it)
            viewModel.attachMessageImage(it.toString())
        }
    }

    LaunchedEffect(state.postForm.error) {
        state.postForm.error?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(state.postForm.successMessage) {
        state.postForm.successMessage?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    LaunchedEffect(Unit) {
        if (hasLocationPermission(context)) {
            requestCurrentLocation(
                context = context,
                onLocationResolved = { location ->
                    viewModel.updateCurrentLocation(location.latitude, location.longitude)
                },
                onUnavailable = viewModel::clearCurrentLocation
            )
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    Scaffold(
        bottomBar = {
            if (state.activeTab != LoopTab.DETAILS) {
                LoopBottomBar(
                    activeTab = state.activeTab,
                    onHome = { viewModel.onTabSelected(LoopTab.HOME) },
                    onSearch = viewModel::focusHomeSearch,
                    onPost = { viewModel.onTabSelected(LoopTab.POST) },
                    onMessages = viewModel::openMessagesInbox,
                    onProfile = viewModel::openOwnProfile
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            when (state.activeTab) {
                LoopTab.HOME -> HomeScreen(state, viewModel)
                LoopTab.POST -> PostScreen(
                    state = state,
                    viewModel = viewModel,
                    onAddPhoto = {
                        if (state.postForm.photos.size >= 5) {
                            Toast.makeText(context, "You can upload up to 5 photos.", Toast.LENGTH_SHORT).show()
                        } else {
                            runCatching {
                                createPostPhotoUri(context)
                            }.onSuccess { captureUri ->
                                pendingPostPhotoUri.value = captureUri
                                postPhotoCamera.launch(captureUri)
                            }.onFailure {
                                Toast.makeText(context, "Unable to open camera right now.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
                LoopTab.MESSAGES -> MessagesScreen(
                    state = state,
                    viewModel = viewModel,
                    onAddImage = { messageImagePicker.launch(arrayOf("image/*")) }
                )
                LoopTab.PROFILE -> ProfileScreen(state, viewModel)
                LoopTab.DETAILS -> ProductDetailsScreen(state, viewModel)
            }
        }
    }
}

@Composable
private fun LoopBottomBar(
    activeTab: LoopTab,
    onHome: () -> Unit,
    onSearch: () -> Unit,
    onPost: () -> Unit,
    onMessages: () -> Unit,
    onProfile: () -> Unit
) {
    NavigationBar {
        NavigationBarItem(selected = activeTab == LoopTab.HOME, onClick = onHome, icon = {
            Icon(Icons.Outlined.Home, contentDescription = "Home")
        }, label = { Text("Home") })
        NavigationBarItem(selected = false, onClick = onSearch, icon = {
            Icon(Icons.Outlined.Search, contentDescription = "Search")
        }, label = { Text("Search") })
        NavigationBarItem(selected = activeTab == LoopTab.POST, onClick = onPost, icon = {
            Icon(Icons.Outlined.AddCircle, contentDescription = "Post")
        }, label = { Text("Post") })
        NavigationBarItem(selected = activeTab == LoopTab.MESSAGES, onClick = onMessages, icon = {
            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = "Messages")
        }, label = { Text("Messages") })
        NavigationBarItem(selected = activeTab == LoopTab.PROFILE, onClick = onProfile, icon = {
            Icon(Icons.Outlined.Person, contentDescription = "Profile")
        }, label = { Text("Profile") })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(state: LoopUiState, viewModel: LoopViewModel) {
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.searchFocusToken) {
        if (state.searchFocusToken > 0) {
            searchFocusRequester.requestFocus()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(shadowElevation = 3.dp) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.homeFilters.query,
                        onValueChange = viewModel::onSearchChanged,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester),
                        shape = RoundedCornerShape(24.dp),
                        placeholder = { Text("What are you looking for?") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        singleLine = true
                    )
                    IconButton(
                        onClick = { viewModel.showFilters(true) },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = "Filters")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadiusSelector(
                        radius = state.homeFilters.radius,
                        distanceUnit = state.distanceUnit,
                        onRadiusSelected = viewModel::onRadiusSelected
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp)
                    ) {
                        DistanceUnit.values().forEach { unit ->
                            TextButton(
                                onClick = { viewModel.setDistanceUnit(unit) },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (state.distanceUnit == unit) MaterialTheme.colorScheme.surface else Color.Transparent)
                            ) {
                                Text(if (unit == DistanceUnit.MILES) "Miles" else "Kms")
                            }
                        }
                    }
                }
            }
        }

        if (!state.isUsingLiveLocation) {
            Surface(
                color = Color(0xFFFFF3CD),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Place, contentDescription = null, tint = Color(0xFF8A6D3B))
                    Text(
                        text = "Enable location for live nearby distances. Using saved approximate distances for now.",
                        color = Color(0xFF8A6D3B)
                    )
                }
            }
        }

        if (state.filteredProducts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No items match your filters.")
            }
        } else {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = WindowInsets.navigationBars.asPaddingValues()
            ) {
                items(state.filteredProducts, key = { it.id }) { product ->
                    ProductCard(
                        product = product,
                        onClick = { viewModel.openDetails(product.id) }
                    )
                }
            }
        }
    }

    if (state.homeFilters.showFilters) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.showFilters(false) },
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            FilterSheet(state, viewModel)
        }
    }
}

@Composable
private fun RadiusSelector(radius: Int, distanceUnit: DistanceUnit, onRadiusSelected: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf(5, 10, 25, 50, 100)) { option ->
            FilterChip(
                selected = radius == option,
                onClick = { onRadiusSelected(option) },
                label = { Text("$option ${if (distanceUnit == DistanceUnit.MILES) "mi" else "km"}") },
                leadingIcon = {
                    Icon(Icons.Outlined.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(state: LoopUiState, viewModel: LoopViewModel) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text("Filters", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Text("Condition", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "New", "Used").forEach { option ->
                FilterChip(
                    selected = state.homeFilters.condition == option,
                    onClick = { viewModel.onConditionSelected(option) },
                    label = { Text(option) }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Price Range", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = state.homeFilters.minPrice,
                onValueChange = { viewModel.onPriceRangeChanged(minPrice = it) },
                modifier = Modifier.weight(1f),
                label = { Text("Min") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            OutlinedTextField(
                value = state.homeFilters.maxPrice,
                onValueChange = { viewModel.onPriceRangeChanged(maxPrice = it) },
                modifier = Modifier.weight(1f),
                label = { Text("Max") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text("Delivery Options", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DeliveryFilter.values().forEach { option ->
                FilterChip(
                    selected = state.homeFilters.delivery == option,
                    onClick = { viewModel.onDeliveryFilterSelected(option) },
                    label = { Text(option.label) }
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = viewModel::resetFilters) { Text("Reset") }
            Button(onClick = { viewModel.showFilters(false) }, modifier = Modifier.weight(1f)) {
                Text("Show Results (${state.filteredProducts.size})")
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ProductCard(product: Product, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.padding(8.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column {
            AsyncImage(
                model = product.imageUrls.firstOrNull(),
                contentDescription = product.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
            )
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${product.currency.symbol}${product.price.toInt()}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = product.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
                TrustBadge(product.seller.isSmsVerified)
            }
        }
    }
}

@Composable
private fun TrustBadge(isVerified: Boolean = true) {
    if (isVerified) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.Shield,
                contentDescription = null,
                tint = Color(0xFF1A531A),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "SMS Verified Only",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF1A531A),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostScreen(state: LoopUiState, viewModel: LoopViewModel, onAddPhoto: () -> Unit) {
    if (state.currentUserProfile == null) {
        AuthRequiredPostCard(
            isAuthConfigured = state.isAuthConfigured,
            onOpenProfile = viewModel::openOwnProfile
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = Color(0xFF1A531A)) {
            Text(
                "Post an Item",
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                color = Color.White,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) { TrustBadge() }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Photos", fontWeight = FontWeight.SemiBold)
                    Text("${state.postForm.photos.size}/5")
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        OutlinedButton(onClick = onAddPhoto, modifier = Modifier.size(104.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.CameraAlt, null)
                                Text("Add")
                            }
                        }
                    }
                    items(state.postForm.photos.size) { index ->
                        Box {
                            AsyncImage(
                                model = state.postForm.photos[index],
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                            TextButton(
                                onClick = { viewModel.removePhoto(index) },
                                modifier = Modifier.align(Alignment.TopEnd)
                            ) { Text("X") }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = state.postForm.currency.name,
                    onValueChange = {},
                    modifier = Modifier.weight(0.8f),
                    readOnly = true,
                    label = { Text("Currency") }
                )
                OutlinedTextField(
                    value = state.postForm.price,
                    onValueChange = viewModel::updatePostPrice,
                    modifier = Modifier.weight(1f),
                    label = { Text("Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Currency.values().forEach { currency ->
                    FilterChip(
                        selected = state.postForm.currency == currency,
                        onClick = { viewModel.updatePostCurrency(currency) },
                        label = { Text(currency.name) }
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Condition", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Condition.values().forEach { condition ->
                        FilterChip(
                            selected = state.postForm.condition == condition,
                            onClick = { viewModel.updatePostCondition(condition) },
                            label = { Text(condition.label) }
                        )
                    }
                }
            }
            OutlinedTextField(
                value = state.postForm.title,
                onValueChange = viewModel::updatePostTitle,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Item Title") }
            )
            OutlinedTextField(
                value = state.postForm.description,
                onValueChange = viewModel::updatePostDescription,
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
                label = { Text("Description") },
                supportingText = { Text("${state.postForm.description.length} / 5000") }
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Delivery Options", fontWeight = FontWeight.SemiBold)
                DeliveryOptionRow(
                    label = "Pickup",
                    description = "Always Free",
                    selected = state.postForm.pickup,
                    onClick = viewModel::togglePickup
                )
                DeliveryOptionRow(
                    label = "Doorstep Delivery",
                    description = "Free",
                    selected = state.postForm.doorstepFree,
                    onClick = viewModel::toggleDoorstepFree
                )
                DeliveryOptionRow(
                    label = "Doorstep Delivery",
                    description = "With Fee",
                    selected = state.postForm.doorstepWithFee,
                    onClick = viewModel::toggleDoorstepWithFee
                )
                if (state.postForm.doorstepWithFee) {
                    OutlinedTextField(
                        value = state.postForm.feeAmount,
                        onValueChange = viewModel::updateFeeAmount,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Fee Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }
            Surface(
                color = Color(0xFFFFF3CD),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Stay Safe: Do not make any payment unless you are confident. Never share your personal information.",
                    modifier = Modifier.padding(16.dp),
                    color = Color(0xFF8A6D3B)
                )
            }
            Text(
                text = if (state.isUsingLiveLocation) {
                    "Your current device location will be attached to this listing."
                } else {
                    "Turn on location to attach an accurate listing location and improve nearby distance results."
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = viewModel::submitPost, modifier = Modifier.fillMaxWidth()) {
                Text("Post Item")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun DeliveryOptionRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(label, fontWeight = FontWeight.Medium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilterChip(selected = selected, onClick = onClick, label = { Text(if (selected) "On" else "Off") })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductDetailsScreen(state: LoopUiState, viewModel: LoopViewModel) {
    val product = state.selectedProduct ?: return
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize()) {
        Box {
            AsyncImage(
                model = product.imageUrls.firstOrNull(),
                contentDescription = product.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(320.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = viewModel::onBackFromDetails, modifier = Modifier.background(Color.Black.copy(alpha = 0.3f), CircleShape)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = Color.White)
                }
                IconButton(
                    onClick = { shareProduct(context = context, product = product) },
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.3f), CircleShape)
                ) {
                    Icon(Icons.Outlined.Share, null, tint = Color.White)
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(product.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${product.currency.symbol}${product.price.toInt()}", style = MaterialTheme.typography.headlineMedium, color = Color(0xFF1A531A), fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.width(12.dp))
                AssistChip(onClick = {}, label = { Text(product.condition.label) })
            }
            TrustBadge(product.seller.isSmsVerified)
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Place, null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (state.isUsingLiveLocation) {
                                "Approx. ${formatDistance(product.distanceMiles, state.distanceUnit)} away"
                            } else {
                                "Approx. ${formatDistance(product.distanceMiles, state.distanceUnit)} away (estimated)"
                            }
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        product.deliveryOptions.tags().forEach { tag ->
                            AssistChip(onClick = {}, label = { Text(tag) })
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Description", fontWeight = FontWeight.SemiBold)
                Text(product.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Card {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = product.seller.avatarUrl,
                        contentDescription = product.seller.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(product.seller.name, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Star, null, modifier = Modifier.size(16.dp), tint = Color(0xFFFFB300))
                            Spacer(Modifier.width(4.dp))
                            Text("${product.seller.rating} (${product.seller.reviewCount} reviews)")
                        }
                    }
                    TextButton(onClick = { viewModel.openProfileForSeller(product.seller.id) }) { Text("View Profile") }
                }
            }
        }
        Surface(shadowElevation = 8.dp) {
            Button(
                onClick = viewModel::openMessagesForSelectedProduct,
                modifier = Modifier.fillMaxWidth().padding(16.dp)
            ) {
                Text("Message Seller")
            }
        }
    }
}

@Composable
private fun MessagesScreen(state: LoopUiState, viewModel: LoopViewModel, onAddImage: () -> Unit) {
    val conversationProducts = state.messageThreads.mapNotNull { thread ->
        state.products.firstOrNull { it.id == thread.productId }
    }
    val activeProduct = state.activeConversationProduct
    val seller = activeProduct?.seller

    if (activeProduct == null || seller == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (conversationProducts.isNotEmpty()) {
                ConversationSelector(
                    products = conversationProducts,
                    activeProductId = state.activeConversationProductId,
                    onSelect = viewModel::selectConversation
                )
            }
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("No conversations yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Open a listing and tap Message Seller to start a chat.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(shadowElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    AsyncImage(
                        model = seller.avatarUrl,
                        contentDescription = seller.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (seller.activeNow) Color(0xFF4CAF50) else Color.Gray)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(seller.name, fontWeight = FontWeight.Bold)
                    Text(
                        activeProduct.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TrustBadge(seller.isSmsVerified)
                }
                TextButton(onClick = { viewModel.openProfileForSeller(seller.id) }) { Text("Profile") }
            }
        }
        if (conversationProducts.isNotEmpty()) {
            ConversationSelector(
                products = conversationProducts,
                activeProductId = state.activeConversationProductId,
                onSelect = viewModel::selectConversation
            )
        }
        Surface(color = Color(0xFFFFF8E1), modifier = Modifier.fillMaxWidth()) {
            Text(
                "Loop does not handle payments. Meet in a public place and verify the item before paying.",
                modifier = Modifier.padding(14.dp),
                color = Color(0xFFBF360C)
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(state.chatMessages, key = { it.id }) { message ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (message.isSentByMe) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        color = if (message.isSentByMe) Color(0xFF1A531A) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            message.imageUri?.let { imageUri ->
                                AsyncImage(
                                    model = imageUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 180.dp, height = 160.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                if (message.text.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                            if (message.text.isNotBlank()) {
                                Text(
                                    message.text,
                                    color = if (message.isSentByMe) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Text(message.timestamp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        state.pendingMessageImageUri?.let { imageUri ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = imageUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))
                    )
                    Text(
                        "Image attached",
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = viewModel::clearPendingMessageImage) { Text("Remove") }
                }
            }
        }
        val canSend = state.draftMessage.isNotBlank() || state.pendingMessageImageUri != null
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            IconButton(onClick = onAddImage) { Icon(Icons.Outlined.Image, null) }
            BasicTextField(
                value = state.draftMessage,
                onValueChange = viewModel::updateDraftMessage,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp)),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        if (state.draftMessage.isBlank()) {
                            Text(
                                "Message ${seller.name}...",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        innerTextField()
                    }
                }
            )
            IconButton(onClick = viewModel::sendMessage, enabled = canSend) {
                Icon(
                    Icons.AutoMirrored.Outlined.Send,
                    null,
                    tint = if (canSend) Color(0xFF1A531A) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ConversationSelector(
    products: List<Product>,
    activeProductId: String?,
    onSelect: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(products, key = { it.id }) { product ->
            FilterChip(
                selected = activeProductId == product.id,
                onClick = { onSelect(product.id) },
                label = {
                    Text(product.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            )
        }
    }
}

@Composable
private fun ProfileScreen(state: LoopUiState, viewModel: LoopViewModel) {
    val context = LocalContext.current
    val profile = state.activeProfile
    if (profile == null) {
        AuthProfileScreen(state = state, viewModel = viewModel)
        return
    }
    val activeListings = state.products.filter { it.seller.id == profile.id }
    val isOwnProfile = profile.id == state.currentUserProfile?.id
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Surface(shadowElevation = 2.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = profile.avatarUrl,
                    contentDescription = profile.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(96.dp).clip(CircleShape)
                )
                Spacer(Modifier.height(12.dp))
                Text(profile.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(profile.memberSince, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                TrustBadge(profile.isSmsVerified)
            }
        }
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Card {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${profile.rating}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Outlined.Star, null, tint = Color(0xFFFFB300))
                    }
                    Text("(${profile.reviewCount} Ratings)")
                }
            }
            Card {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("About", fontWeight = FontWeight.SemiBold)
                    Text(profile.bio, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(
                color = Color(0xFFEAF6EA),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Shield, null, tint = Color(0xFF1A531A))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Verification Status", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (profile.isSmsVerified) "SMS Verified Only" else "Verification Pending",
                            color = if (profile.isSmsVerified) Color(0xFF1A531A) else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Active Listings (${activeListings.size})", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(activeListings, key = { it.id }) { item ->
                        Card(onClick = { viewModel.openDetails(item.id) }, modifier = Modifier.width(160.dp)) {
                            Column {
                                AsyncImage(
                                    model = item.imageUrls.firstOrNull(),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(96.dp)
                                )
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${item.currency.symbol}${item.price.toInt()}", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            if (!isOwnProfile) {
                OutlinedButton(
                    onClick = {
                        Toast.makeText(context, "Thanks. We’ll review this report.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Report User", color = Color.Red)
                }
            } else {
                OutlinedButton(
                    onClick = viewModel::signOut,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sign Out")
                }
            }
        }
    }
}

@Composable
private fun AuthRequiredPostCard(isAuthConfigured: Boolean, onOpenProfile: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Verify your phone before posting", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (isAuthConfigured) {
                        "Loop now uses Supabase phone OTP for seller identity. Sign in from the Profile tab first."
                    } else {
                        "Supabase is not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties, then verify your phone from Profile."
                    },
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onOpenProfile) {
                    Text("Open Profile")
                }
            }
        }
    }
}

@Composable
private fun AuthProfileScreen(state: LoopUiState, viewModel: LoopViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Phone Verification", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    if (state.isAuthConfigured) {
                        "Sign in with your phone number to create listings with a real verified seller identity. Use international format, for example +14165550123."
                    } else {
                        "Supabase is not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties before testing phone OTP."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = state.authForm.phoneNumber,
                    onValueChange = viewModel::updateAuthPhoneNumber,
                    label = { Text("Phone Number") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    enabled = state.isAuthConfigured && !state.authForm.isBusy,
                    singleLine = true
                )
                if (state.authForm.isAwaitingOtp) {
                    OutlinedTextField(
                        value = state.authForm.otpCode,
                        onValueChange = viewModel::updateAuthOtpCode,
                        label = { Text("SMS Code") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = !state.authForm.isBusy,
                        singleLine = true
                    )
                }
                state.authForm.infoMessage?.let {
                    Text(it, color = Color(0xFF1A531A), fontWeight = FontWeight.SemiBold)
                }
                state.authForm.errorMessage?.let {
                    Text(it, color = Color.Red, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = viewModel::requestPhoneOtp,
                    enabled = state.isAuthConfigured && !state.authForm.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.authForm.isRequestingOtp) "Sending..." else "Send OTP")
                }
                if (state.authForm.isAwaitingOtp) {
                    OutlinedButton(
                        onClick = viewModel::verifyPhoneOtp,
                        enabled = !state.authForm.isBusy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (state.authForm.isVerifyingOtp) "Verifying..." else "Verify OTP")
                    }
                }
            }
        }
    }
}

private fun shareProduct(context: android.content.Context, product: Product) {
    val listingLink = "https://loop.app/item/${product.id}"
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, product.title)
        putExtra(Intent.EXTRA_TEXT, "Check out ${product.title} on Loop: $listingLink")
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share listing"))
}

private fun createPostPhotoUri(context: android.content.Context): Uri {
    val imageDirectory = File(context.filesDir, "images").apply { mkdirs() }
    val imageFile = File.createTempFile("loop_item_", ".jpg", imageDirectory)
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", imageFile)
}

private fun deleteCapturedImage(context: android.content.Context, uri: Uri) {
    runCatching {
        context.contentResolver.delete(uri, null, null)
    }
}

private fun persistImageReadPermission(context: android.content.Context, uri: android.net.Uri) {
    runCatching {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

private fun hasLocationPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
}

private fun requestCurrentLocation(
    context: Context,
    onLocationResolved: (GeoPoint) -> Unit,
    onUnavailable: () -> Unit = {}
) {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: run {
        onUnavailable()
        return
    }
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    val fallbackLocation = providers.mapNotNull { provider ->
        runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
    }.maxByOrNull { location -> location.time }
    val activeProvider = providers.firstOrNull { provider ->
        runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false)
    }
    if (activeProvider == null) {
        fallbackLocation?.let { location ->
            onLocationResolved(GeoPoint(latitude = location.latitude, longitude = location.longitude))
        } ?: onUnavailable()
        return
    }
    runCatching {
        LocationManagerCompat.getCurrentLocation(
            locationManager,
            activeProvider,
            CancellationSignal(),
            ContextCompat.getMainExecutor(context)
        ) { location: android.location.Location? ->
            val resolvedLocation = location ?: fallbackLocation
            if (resolvedLocation != null) {
                onLocationResolved(GeoPoint(latitude = resolvedLocation.latitude, longitude = resolvedLocation.longitude))
            } else {
                onUnavailable()
            }
        }
    }.onFailure {
        fallbackLocation?.let { location ->
            onLocationResolved(GeoPoint(latitude = location.latitude, longitude = location.longitude))
        } ?: onUnavailable()
    }
}

private fun formatDistance(distanceMiles: Double, unit: DistanceUnit): String {
    val displayValue = unit.fromMiles(distanceMiles)
    val rounded = if (displayValue < 10) String.format("%.1f", displayValue) else displayValue.toInt().toString()
    return "$rounded ${unit.shortLabel}"
}