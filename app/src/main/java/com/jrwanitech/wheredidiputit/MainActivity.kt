package com.jrwanitech.wheredidiputit

import android.os.Bundle
import android.widget.Toast
import android.content.Intent
import android.content.ActivityNotFoundException
import android.content.Context
import android.app.Activity
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Switch
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import android.util.Base64
import coil.compose.rememberAsyncImagePainter
import androidx.lifecycle.lifecycleScope
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.core.content.edit
import androidx.compose.runtime.mutableLongStateOf
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import com.jrwanitech.wheredidiputit.ui.theme.WhereDidIPutItTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds




class MainActivity : FragmentActivity() {

    private lateinit var database: AppDatabase

    /*
     * Delete a photo only if no saved item uses it.
     */
    private suspend fun deletePhotoIfUnused(photoPath: String?) {

        if (photoPath.isNullOrBlank()) {
            return
        }

        val savedItems = database.itemDao().getAllItems()

        val photoStillInUse = savedItems.any { item ->
            item.photoPath == photoPath
        }

        if (!photoStillInUse) {
            val photoFile = File(photoPath)

            if (photoFile.exists()) {
                photoFile.delete()
            }
        }
    }


    private var selectedPhotoUri by mutableStateOf<Uri?>(null)

    private val pickItemPhoto =
        registerForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                selectedPhotoUri = uri
            }
        }


    private val createBackupFile =
        registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            if (uri != null) {
                lifecycleScope.launch {
                    try {
                        val backupItems = database.itemDao().getAllItems()

                        val outputStream =
                            contentResolver.openOutputStream(uri)

                        if (outputStream == null) {
                            Toast.makeText(
                                this@MainActivity,
                                "Could not create the backup file.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            outputStream.use { stream ->
                                BackupManager.createBackup(
                                    context = this@MainActivity,
                                    items = backupItems,
                                    outputStream = stream
                                )
                            }

                            Toast.makeText(
                                this@MainActivity,
                                "Backup created successfully!",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@MainActivity,
                            "Backup failed: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }



    private val restoreBackupFile =
        registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                lifecycleScope.launch {
                    try {
                        val inputStream =
                            contentResolver.openInputStream(uri)

                        if (inputStream == null) {
                            Toast.makeText(
                                this@MainActivity,
                                "Could not open the backup file.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            val restoredItems = inputStream.use { stream ->
                                BackupManager.restoreBackup(
                                    context = this@MainActivity,
                                    inputStream = stream
                                )
                            }

                            if (restoredItems.isNotEmpty()) {
                                restoredItems.forEach { item ->
                                    database.itemDao()
                                        .insertOrReplaceItem(item)
                                }

                                Toast.makeText(
                                    this@MainActivity,
                                    "${restoredItems.size} item(s) restored successfully.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                Toast.makeText(
                                    this@MainActivity,
                                    "No valid items were found in the backup.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@MainActivity,
                            "Restore failed: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        database = AppDatabase.getDatabase(this)

        setContent {

            WhereDidIPutItTheme {

                val appLockPreferences = remember {
                    getSharedPreferences(
                        "where_did_i_put_it_settings",
                         MODE_PRIVATE
                    )
                }

                var currentScreen by remember {
                    mutableStateOf(
                        if (appLockPreferences.getBoolean("app_lock_enabled", false)) {
                            "lock"
                        } else {
                            "home"
                        }
                    )
                }

                var screenBeforeLock by remember {
                    mutableStateOf("home")
                }

                var backgroundedAt by remember {
                    mutableLongStateOf(0L)
                }

                var lastInteractionAt by remember {
                    mutableLongStateOf(SystemClock.elapsedRealtime())
                }

                DisposableEffect(Unit) {

                    val lifecycleObserver = LifecycleEventObserver { _, event ->

                        when (event) {

                            Lifecycle.Event.ON_STOP -> {
                                // Record when the app moves to the background.
                                backgroundedAt = SystemClock.elapsedRealtime()
                            }

                            Lifecycle.Event.ON_START -> {
                                // Check how long the app was in the background.
                                if (backgroundedAt > 0L) {

                                    val timeAway =
                                        SystemClock.elapsedRealtime() - backgroundedAt

                                    val appLockIsEnabled =
                                        appLockPreferences.getBoolean(
                                            "app_lock_enabled",
                                            false
                                        )

                                    val inactivityTimeout = appLockPreferences.getLong(
                                        "inactivity_timeout",
                                        30_000L
                                    )

                                    if (
                                        appLockIsEnabled &&
                                        timeAway >= inactivityTimeout &&
                                        currentScreen != "lock"
                                    ) {
                                        screenBeforeLock = currentScreen
                                        currentScreen = "lock"
                                    }

                                    // Reset the background timer.
                                    backgroundedAt = 0L
                                }
                                // Reset the inactivity timer when the app returns.
                                lastInteractionAt = SystemClock.elapsedRealtime()
                            }

                            else -> Unit
                        }
                    }

                    lifecycle.addObserver(lifecycleObserver)

                    onDispose {
                        lifecycle.removeObserver(lifecycleObserver)
                    }
                }

                LaunchedEffect(Unit) {
                    while (true) {
                        delay(500.milliseconds)

                        val appLockIsEnabled =
                            appLockPreferences.getBoolean("app_lock_enabled", false)

                        val inactivityTimeout =
                            appLockPreferences.getLong("inactivity_timeout", 30_000L)

                        if (
                            appLockIsEnabled &&
                            currentScreen != "lock" &&
                            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        ) {
                            val inactiveFor =
                                SystemClock.elapsedRealtime() - lastInteractionAt

                            if (inactiveFor >= inactivityTimeout) {
                                screenBeforeLock = currentScreen
                                currentScreen = "lock"
                            }
                        }
                    }
                }

                var items by remember {
                    mutableStateOf<List<Item>>(emptyList())
                }

                var itemsLoaded by remember {
                    mutableStateOf(false)
                }

                var selectedItem by remember {
                    mutableStateOf<Item?>(null)
                }

                var searchText by remember {
                    mutableStateOf("")
                }

                var showDeleteDialog by remember {
                    mutableStateOf(false)
                }

                var showRestoreDialog by remember { mutableStateOf(false) }

                /*
                 * Load items from the Room database
                 */
                LaunchedEffect(currentScreen) {
                    if (currentScreen == "home" && !itemsLoaded) {
                        items = database.itemDao().getAllItems()
                        itemsLoaded = true
                    }
                }

                /*
                 * SEARCH FILTER
                 *
                 * Search works across:
                 * - Item name
                 * - Location
                 * - Specific place
                 * - Container
                 * - Notes
                 * - Category
                 */
                val filteredItems = items.filter { item ->

                    item.name.contains(
                        searchText,
                        ignoreCase = true
                    ) ||
                            item.location.contains(
                                searchText,
                                ignoreCase = true
                            ) ||
                            item.specificPlace.contains(
                                searchText,
                                ignoreCase = true
                            ) ||
                            item.container.contains(
                                searchText,
                                ignoreCase = true
                            ) ||
                            item.notes.contains(
                                searchText,
                                ignoreCase = true
                            ) ||
                            item.category.contains(
                                searchText,
                                ignoreCase = true
                            )
                }

                Scaffold(
                    modifier = Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)

                                if (event.changes.any { it.pressed }) {
                                    lastInteractionAt = SystemClock.elapsedRealtime()
                                }
                            }
                        }
                    }
                ) { innerPadding ->

                    if (currentScreen == "lock") {

                        PinVerificationScreen(
                            modifier = Modifier.padding(innerPadding),
                            onUnlockSuccess = {
                                lastInteractionAt = SystemClock.elapsedRealtime()
                                currentScreen = screenBeforeLock
                            }
                        )

                    } else if (currentScreen == "home") {

                        if (!itemsLoaded) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        } else {
                            HomeScreen(
                                modifier = Modifier.padding(innerPadding),
                                items = filteredItems,
                                searchText = searchText,
                                onSearchTextChange = {
                                    searchText = it
                                },
                                onAddItem = {

                                    currentScreen = "add"
                                },
                                onItemClick = { item ->

                                    selectedItem = item
                                    currentScreen = "details"
                                },
                                onAboutHelp = {
                                    currentScreen = "about"
                                },
                                onPrivacySecurity = {
                                    currentScreen = "privacy"
                                }
                            )
                        }

                    } else if (currentScreen == "add") {


                        AddItemScreen(
                            modifier = Modifier.padding(innerPadding),

                            onPickPhoto = {
                                pickItemPhoto.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },

                            photoUri = selectedPhotoUri,


                            onSave = { newItem ->
                                lifecycleScope.launch {
                                    val savedPhotoPath = selectedPhotoUri?.let { uri ->
                                        val photoDirectory = File(
                                            filesDir,
                                            "item_photos"
                                        )

                                        if (!photoDirectory.exists()) {
                                            photoDirectory.mkdirs()
                                        }

                                        val mimeType = contentResolver.getType(uri)

                                        val extension = when (mimeType) {
                                            "image/png" -> ".png"
                                            "image/webp" -> ".webp"
                                            "image/gif" -> ".gif"
                                            "image/heic" -> ".heic"
                                            "image/heif" -> ".heif"
                                            else -> ".jpg"
                                        }

                                        val photoFile = File(
                                            photoDirectory,
                                            "item_${System.currentTimeMillis()}$extension"
                                        )

                                        contentResolver.openInputStream(uri)?.use { input ->
                                            photoFile.outputStream().use { output ->
                                                input.copyTo(output)
                                            }
                                            photoFile.absolutePath
                                        }
                                    }

                                    val itemToSave = newItem.copy(
                                        photoPath = savedPhotoPath
                                    )

                                    database
                                        .itemDao()
                                        .insertItem(itemToSave)

                                    items = database
                                        .itemDao()
                                        .getAllItems()

                                    selectedPhotoUri = null
                                    currentScreen = "home"
                                }
                            },

                            onCancel = {
                                currentScreen = "home"
                            }
                        )


                    } else if (
                        currentScreen == "details" &&
                        selectedItem != null
                    ) {

                        ItemDetailsScreen(
                            modifier = Modifier.padding(innerPadding),
                            item = selectedItem!!,

                            onBack = {

                                selectedItem = null
                                currentScreen = "home"
                            },

                            onEdit = {

                                currentScreen = "edit"
                            },

                            onDelete = {

                                showDeleteDialog = true
                            }
                        )

                    } else if (
                        currentScreen == "edit" &&
                        selectedItem != null
                    ) {

                        EditItemScreen(
                            modifier = Modifier.padding(innerPadding),
                            item = selectedItem!!,

                            photoUri = selectedPhotoUri,
                            onPickPhoto = {
                                pickItemPhoto.launch(
                                    PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },


                            onSave = { updatedItem, replacementPhotoUri, shouldRemovePhoto ->
                                lifecycleScope.launch {

                                    val oldPhotoPath = updatedItem.photoPath

                                    val finalPhotoPath = when {
                                        shouldRemovePhoto -> null

                                        replacementPhotoUri != null -> {
                                            val photoDirectory = File(
                                                filesDir,
                                                "item_photos"
                                            )

                                            if (!photoDirectory.exists()) {
                                                photoDirectory.mkdirs()
                                            }

                                            val mimeType =
                                                contentResolver.getType(replacementPhotoUri)

                                            val extension = when (mimeType) {
                                                "image/png" -> ".png"
                                                "image/webp" -> ".webp"
                                                "image/gif" -> ".gif"
                                                "image/heic" -> ".heic"
                                                "image/heif" -> ".heif"
                                                else -> ".jpg"
                                            }

                                            val photoFile = File(
                                                photoDirectory,
                                                "item_${System.currentTimeMillis()}$extension"
                                            )

                                            contentResolver
                                                .openInputStream(replacementPhotoUri)
                                                ?.use { input ->
                                                    photoFile.outputStream().use { output ->
                                                        input.copyTo(output)
                                                    }
                                                    photoFile.absolutePath
                                                } ?: updatedItem.photoPath
                                        }

                                        else -> updatedItem.photoPath
                                    }

                                    val itemToUpdate = updatedItem.copy(
                                        photoPath = finalPhotoPath
                                    )

                                    database
                                        .itemDao()
                                        .updateItem(itemToUpdate)

                                    if (replacementPhotoUri != null && oldPhotoPath != finalPhotoPath) {
                                        deletePhotoIfUnused(oldPhotoPath)
                                    }

                                    if (shouldRemovePhoto) {
                                        deletePhotoIfUnused(oldPhotoPath)
                                    }

                                    items = database
                                        .itemDao()
                                        .getAllItems()

                                    selectedItem = itemToUpdate
                                    selectedPhotoUri = null
                                    currentScreen = "details"
                                }
                            },

                            onCancel = {

                                currentScreen = "details"
                            }
                        )
                    }
                    else if (currentScreen == "about") {

                        AboutHelpScreen(
                            modifier = Modifier.fillMaxSize(),
                            onBack = {
                                currentScreen = "home"
                            },
                            onBackup = {
                                createBackupFile.launch("where_did_i_put_it_backup.zip")
                            },
                            onRestore = {
                                showRestoreDialog = true
                            }
                        )
                    }
                    else if (currentScreen == "privacy") {
                        PrivacySecurityScreen(
                            modifier = Modifier.padding(innerPadding),
                            onBack = {
                                currentScreen = "home"
                            }
                        )
                    }
                }

                /*
                 * DELETE CONFIRMATION DIALOG
                 */
                if (showDeleteDialog) {

                    AlertDialog(
                        onDismissRequest = {
                            showDeleteDialog = false
                        },

                        title = {
                            Text("Delete Item?")
                        },

                        text = {

                            Text(
                                text = if (selectedItem != null) {
                                    "Are you sure you want to delete \"${selectedItem!!.name}\"?"
                                } else {
                                    "Are you sure you want to delete this item?"
                                }
                            )
                        },

                        confirmButton = {

                            Button(
                                onClick = {

                                    selectedItem?.let { item ->

                                        lifecycleScope.launch {

                                            val photoPathToDelete = item.photoPath

                                            database
                                                .itemDao()
                                                .deleteItem(item)

                                            deletePhotoIfUnused(photoPathToDelete)

                                            items = database
                                                .itemDao()
                                                .getAllItems()

                                            selectedItem = null

                                            currentScreen = "home"

                                            showDeleteDialog = false
                                        }
                                    }
                                }
                            ) {

                                Text("DELETE")
                            }
                        },

                        dismissButton = {

                            Button(
                                onClick = {
                                    showDeleteDialog = false
                                }
                            ) {

                                Text("CANCEL")
                            }
                        }
                    )
                }

                if (showRestoreDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            showRestoreDialog = false
                        },
                        title = {
                            Text("Restore Backup?")
                        },
                        text = {
                            Text(
                                "Restoring a backup may replace existing items with the same ID. Do you want to continue?"
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showRestoreDialog = false

                                    restoreBackupFile.launch(
                                        arrayOf("application/zip", "application/octet-stream")
                                    )
                                }
                            ) {
                                Text("RESTORE")
                            }
                        },
                        dismissButton = {
                            Button(
                                onClick = {
                                    showRestoreDialog = false
                                }
                            ) {
                                Text("CANCEL")
                            }
                        }
                    )
                }
            }
        }
    }
}



/*
 * ------------------------------------------------------------
 * CATEGORY ICON
 * ------------------------------------------------------------
 */

fun getCategoryIcon(category: String): String {

    return when (category) {

        "Documents" -> "📄"

        "Keys" -> "🔑"

        "Electronics" -> "💻"

        "Clothing" -> "👕"

        "Tools" -> "🔧"

        "Household" -> "🏠"

        else -> "📦"
    }
}


/*
 * ------------------------------------------------------------
 * FORMAT ITEM DATE
 * ------------------------------------------------------------
 */

fun formatItemDate(timestamp: Long): String {
    val formatter = SimpleDateFormat(
        "MMMM d, yyyy",
        Locale.getDefault()
    )
    return formatter.format(Date(timestamp))
}

fun formatUpdatedDate(timestamp: Long): String {
    val formatter = SimpleDateFormat(
        "MMMM d, yyyy",
        Locale.getDefault()
    )
    return formatter.format(Date(timestamp))
}

/*
 * ------------------------------------------------------------
 * HOME SCREEN
 * ------------------------------------------------------------
 */


@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    items: List<Item>,
    searchText: String,
    onSearchTextChange: (String) -> Unit,
    onAddItem: () -> Unit,
    onItemClick: (Item) -> Unit,
    onAboutHelp: () -> Unit,
    onPrivacySecurity: () -> Unit
) {

    val scrollState = rememberScrollState()

    /*
     * SORTING
     */
    var sortOption by remember {
        mutableStateOf("Newest")
    }

    /*
     * SORT MENU
     */
    var sortMenuExpanded by remember {
        mutableStateOf(false)
    }

    /*
     * CATEGORY FILTER
     */
    var selectedCategory by remember {
        mutableStateOf("All")
    }

    var importantOnly by remember {
        mutableStateOf(false)
    }

    /*
     * CATEGORY OPTIONS
     */
    val categories = listOf(
        "All",
        "Documents",
        "Keys",
        "Electronics",
        "Clothing",
        "Tools",
        "Household",
        "Other"
    )

    /*
     * CATEGORY FILTERING
     */
    val categoryFilteredItems = if (selectedCategory == "All") {
        items
    } else {
        items.filter { item ->
            item.category == selectedCategory
        }
    }

    val filteredByImportance = if (importantOnly) {
        categoryFilteredItems.filter { item ->
            item.isImportant
        }
    } else {
        categoryFilteredItems
    }

    val categoryScrollState = rememberScrollState()

    /*
     * SORTING
     */
    val sortedItems = when (sortOption) {

        "Oldest" ->
            filteredByImportance.sortedBy {
                it.createdAt
            }

        "A–Z" ->
            filteredByImportance.sortedBy {
                it.name.lowercase()
            }

        else ->
            filteredByImportance.sortedByDescending {
                it.createdAt
            }
    }

    /*
     * MAIN HOME SCREEN
     */
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(horizontal = 20.dp)
    ) {

        /*
         * FIXED HEADER AND FILTER AREA
         */
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
        ) {

            /*
             * APP HEADER
             */
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Image(
                    painter = painterResource(
                        id = R.drawable.jrwanix_digital_labs
                    ),
                    contentDescription = "JRWanix Digital Labs logo",
                    modifier = Modifier.size(100.dp),
                    contentScale = ContentScale.Fit
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column {

                    Text(
                        text = "Where Did I Put It?",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Your belongings, always within reach.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            /*
             * SEARCH
             */
            OutlinedTextField(
                value = searchText,
                onValueChange = onSearchTextChange,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text("Search your items")
                },
                placeholder = {
                    Text("e.g. keys, passport, charger")
                },
                leadingIcon = {
                    Text("🔍")
                },
                trailingIcon = {
                    if (searchText.isNotEmpty()) {
                        Button(
                            onClick = {
                                onSearchTextChange("")
                                selectedCategory = "All"
                                importantOnly = false
                            }
                        ) {
                            Text("CLEAR")
                        }
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = Color(0xFF1769C2),
                    unfocusedBorderColor = Color(0xFFB7CBE5),
                    cursorColor = Color(0xFF1769C2)
                ),
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))
            Spacer(modifier = Modifier.height(12.dp))

            /*
             * SORT + CATEGORY + IMPORTANT FILTERS
             */
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {

                /*
                 * SORT BUTTON
                 */
                Box {

                    Button(
                        onClick = {
                            sortMenuExpanded = !sortMenuExpanded
                        },
                        modifier = Modifier.height(38.dp),
                        contentPadding = PaddingValues(
                            horizontal = 10.dp,
                            vertical = 0.dp
                        ),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDCEBFF),
                            contentColor = Color(0xFF0755B8)
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ) {

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = "Sort",
                                modifier = Modifier.size(20.dp)
                            )

                            Spacer(modifier = Modifier.width(4.dp))

                            Text(
                                text = "Sort",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Text(
                                text = "⌄",
                                fontSize = 13.sp
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = {
                            sortMenuExpanded = false
                        }
                    ) {

                        DropdownMenuItem(
                            text = { Text("Newest") },
                            onClick = {
                                sortOption = "Newest"
                                sortMenuExpanded = false
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("Oldest") },
                            onClick = {
                                sortOption = "Oldest"
                                sortMenuExpanded = false
                            }
                        )

                        DropdownMenuItem(
                            text = { Text("A–Z") },
                            onClick = {
                                sortOption = "A–Z"
                                sortMenuExpanded = false
                            }
                        )
                    }
                }

                /*
                 * VERTICAL DIVIDER
                 */
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .width(1.dp)
                        .height(48.dp)
                        .background(Color(0xFF1769C2))
                )

                /*
                 * CATEGORY AND IMPORTANT SECTION
                 */
                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    /*
                     * CATEGORY TITLE + IMPORTANT BUTTON
                     */
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Icon(
                                imageVector = Icons.Filled.Category,
                                contentDescription = "Categories",
                                modifier = Modifier.size(18.dp),
                                tint = Color(0xFF24415F)
                            )

                            Spacer(modifier = Modifier.width(5.dp))

                            Text(
                                text = "CATEGORY",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF24415F)
                            )
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        FilterChip(
                            selected = importantOnly,
                            onClick = {
                                importantOnly = !importantOnly
                            },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {

                                    Text(
                                        text = "★",
                                        color = if (importantOnly) Color.Yellow
                                        else Color(0xFF24415F),
                                        fontSize = 15.sp
                                    )

                                    Spacer(modifier = Modifier.width(4.dp))

                                    Text(
                                        text = "Important",
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.White,
                                labelColor = Color(0xFF24415F),
                                selectedContainerColor = Color(0xFF1769C2),
                                selectedLabelColor = Color.White
                            )
                        )
                    }

                    /*
                     * CATEGORY CHIPS WITH SCROLL INDICATOR
                     */
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        // LEFT ARROW
                        if (
                            categoryScrollState.canScrollBackward &&
                            !categoryScrollState.canScrollForward
                        ) {

                            Text(
                                text = "‹",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0755B8),
                                modifier = Modifier.padding(end = 5.dp)
                            )
                        }

                        // SCROLLABLE CATEGORY LIST
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(categoryScrollState),
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            categories.forEach { categoryOption ->

                                FilterChip(
                                    selected = selectedCategory == categoryOption,
                                    onClick = {
                                        selectedCategory = categoryOption
                                    },
                                    label = {
                                        Text(
                                            categoryOption,
                                            fontSize = 11.sp
                                        )
                                    },
                                    modifier = Modifier.padding(end = 4.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = Color.White,
                                        labelColor = Color(0xFF24415F),
                                        selectedContainerColor = Color(0xFF0755B8),
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }

                        // RIGHT ARROW
                        if (categoryScrollState.canScrollForward) {

                            Text(
                                text = "›",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0755B8),
                                modifier = Modifier.padding(start = 5.dp)
                            )
                        }
                    }
                }
            }
        } // END FIXED HEADER AND FILTER AREA

        /*
         * SCROLLABLE ITEM CONTENT
         */
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
        ) {

            Spacer(modifier = Modifier.height(8.dp))

            /*
             * COMPACT VISIBLE ITEM LIST
             */

            // SHOW SEARCH RESULTS COUNT
            if (searchText.isNotBlank() && sortedItems.isNotEmpty()) {

                Text(
                    text = "${sortedItems.size} result(s) found.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))
            }

            /*
             * DISPLAY SAVED ITEMS
             */
            sortedItems.forEach { item ->

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    onClick = {
                        onItemClick(item)
                    }
                ) {

                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        /*
                         * ITEM PHOTO OR NO-PHOTO PLACEHOLDER
                         */
                        if (!item.photoPath.isNullOrBlank()) {

                            Image(
                                painter = rememberAsyncImagePainter(item.photoPath),
                                contentDescription = "Photo of ${item.name}",
                                modifier = Modifier
                                    .height(84.dp)
                                    .fillMaxWidth(0.28f)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )

                        } else {

                            Box(
                                modifier = Modifier
                                    .height(84.dp)
                                    .fillMaxWidth(0.28f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFEAF1FA))
                                    .border(
                                        width = 1.dp,
                                        color = Color(0xFFCAD8E8),
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {

                                    Icon(
                                        imageVector = Icons.Outlined.Image,
                                        contentDescription = null,
                                        tint = Color(0xFF7890AA),
                                        modifier = Modifier.size(25.dp)
                                    )

                                    Text(
                                        text = "No Photo",
                                        fontSize = 10.sp,
                                        color = Color(0xFF60758D)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        /*
                         * ITEM INFORMATION
                         */
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {

                            // ITEM NAME AND IMPORTANT STAR
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {

                                Text(
                                    text = "${getCategoryIcon(item.category)} ${item.name}",
                                    style = MaterialTheme.typography.titleMedium
                                )

                                if (item.isImportant) {
                                    Text(
                                        text = " ⭐",
                                        fontSize = 16.sp
                                    )
                                }
                            }

                            // CATEGORY
                            Text(
                                text = item.category,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Spacer(modifier = Modifier.height(3.dp))
                            Spacer(modifier = Modifier.height(5.dp))

                            // LOCATION
                            Text(
                                text = "📍 ${item.location.ifBlank { "Not specified" }}",
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            // SPECIFIC PLACE
                            if (item.specificPlace.isNotBlank()) {

                                Text(
                                    text = "📌 ${item.specificPlace}",
                                    style = MaterialTheme.typography.bodySmall
                                )

                                Spacer(modifier = Modifier.height(2.dp))
                            }

                            // CONTAINER
                            if (item.container.isNotBlank()) {

                                Text(
                                    text = "📦 ${item.container}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Spacer(modifier = Modifier.height(5.dp))

                            Text(
                                text = "VIEW DETAILS →",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            /*
             * NO ITEMS AFTER FILTERING
             */
            if (sortedItems.isEmpty()) {

                if (items.isEmpty()) {

                    /*
                     * NO ITEMS AT ALL
                     */
                    if (searchText.isBlank()) {

                        Spacer(modifier = Modifier.height(30.dp))

                        Text(
                            text = "📦",
                            fontSize = 48.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "No Items Yet",
                            fontSize = 26.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Start adding your belongings so you can quickly remember where you put them.",
                            fontSize = 16.sp
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Button(
                            onClick = onAddItem,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1769C2),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {

                            Text(
                                text = "ADD YOUR FIRST ITEM",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                    } else {

                        /*
                         * NO SEARCH RESULTS
                         */
                        Spacer(modifier = Modifier.height(20.dp))

                        Text(
                            text = "🔍",
                            fontSize = 42.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "No Items Found",
                            fontSize = 26.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "We couldn't find anything matching your search.",
                            fontSize = 16.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Try another item, location, or category.",
                            fontSize = 16.sp
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Button(
                            onClick = {
                                onSearchTextChange("")
                                selectedCategory = "All"
                                importantOnly = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("CLEAR SEARCH & FILTERS")
                        }
                    }

                } else {

                    /*
                     * ITEMS EXIST, BUT FILTER RETURNED NONE
                     */
                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "🔎",
                        fontSize = 42.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "No Matching Items",
                        fontSize = 26.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = when {
                            importantOnly && selectedCategory != "All" ->
                                "No important items found in the \"$selectedCategory\" category."

                            importantOnly ->
                                "You haven't marked any items as important yet."

                            selectedCategory != "All" ->
                                "No items found in the \"$selectedCategory\" category."

                            else ->
                                "No items match your search."
                        },
                        fontSize = 16.sp
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            selectedCategory = "All"
                            onSearchTextChange("")
                            importantOnly = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Text("CLEAR FILTERS")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            /*
             * ADD ITEM BUTTON
             */
            Button(
                onClick = onAddItem,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1769C2),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp)
            ) {

                Text(
                    text = "+ ADD ITEM",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            /*
             * ABOUT & HELP
             */
            TextButton(
                onClick = onAboutHelp,
                modifier = Modifier.fillMaxWidth()
            ) {

                Text(
                    text = "ℹ About & Help",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1769C2)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            /*
             * PRIVACY & SECURITY
             */
            TextButton(
                onClick = onPrivacySecurity,
                modifier = Modifier.fillMaxWidth()
            ) {

                Text(
                    text = "🔒 Privacy & Security",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF1769C2)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

        } // END SCROLLABLE ITEM CONTENT

    } // END MAIN HOME SCREEN COLUMN
}



/*
 * ------------------------------------------------------------
 * ADD ITEM SCREEN
 * ------------------------------------------------------------
 */


@Composable
fun AddItemScreen(
    modifier: Modifier = Modifier,
    onPickPhoto: () -> Unit,
    photoUri: Uri?,
    onSave: (Item) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var isImportant by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var specificPlace by remember { mutableStateOf("") }
    var voiceTranscript by remember { mutableStateOf("") }
    var container by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Other") }
    var nameError by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    val categories = listOf(
        "Documents",
        "Keys",
        "Electronics",
        "Clothing",
        "Tools",
        "Household",
        "Other"
    )

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()

            if (!spokenText.isNullOrBlank()) {
                voiceTranscript = spokenText

                val parsedEntry = SmartVoiceParser.parse(spokenText)

                name = parsedEntry.itemName
                nameError = false

                if (parsedEntry.location.isNotBlank()) {
                    location = parsedEntry.location
                }
            }
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = 20.dp,
                bottom = 24.dp
            )
    ) {


        // SCREEN HEADER
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Add New Item",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Save your item's details so you can find it easily later.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // COMPACT PHOTO SECTION
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📷",
                        fontSize = 24.sp
                    )

                    Spacer(modifier = Modifier.padding(horizontal = 6.dp))

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Item Photo",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            text = "Add a photo to recognize your item.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (photoUri != null) {
                    Spacer(modifier = Modifier.height(10.dp))

                    Image(
                        painter = rememberAsyncImagePainter(photoUri),
                        contentDescription = "Selected item photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onPickPhoto,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (photoUri == null) {
                            "CHOOSE PHOTO"
                        } else {
                            "CHANGE PHOTO"
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))


        // COMPACT SMART VOICE ENTRY SECTION
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🎤",
                        fontSize = 24.sp
                    )

                    Spacer(modifier = Modifier.padding(horizontal = 6.dp))

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Smart Voice Entry",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            text = "Speak naturally to enter item details.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE,
                                Locale.getDefault().toLanguageTag()
                            )
                            putExtra(
                                RecognizerIntent.EXTRA_PROMPT,
                                "Describe your item and where you put it"
                            )
                        }

                        try {
                            speechLauncher.launch(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(
                                context,
                                "Speech recognition is not available on this device.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("🎙 SPEAK ITEM DETAILS")
                }

                if (voiceTranscript.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Recognized speech:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = voiceTranscript,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Spacer(modifier = Modifier.height(20.dp))


        // COMPACT ITEM INFORMATION SECTION
        Text(
            text = "Item Information",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {

                // ITEM NAME
                TextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Item name")
                    },
                    placeholder = {
                        Text("e.g. Passport, house keys, laptop charger")
                    },
                    isError = nameError,
                    singleLine = true
                )

                if (nameError) {
                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Item name is required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // CATEGORY SELECTION
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Category",
                            style = MaterialTheme.typography.titleSmall
                        )

                        Text(
                            text = "Choose an item category",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box {
                        Button(
                            onClick = {
                                categoryExpanded = !categoryExpanded
                            }
                        ) {
                            Text("$category ▼")
                        }

                        DropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = {
                                categoryExpanded = false
                            }
                        ) {
                            categories.forEach { categoryOption ->
                                DropdownMenuItem(
                                    text = {
                                        Text(categoryOption)
                                    },
                                    onClick = {
                                        category = categoryOption
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ACCESSIBLE IMPORTANT ITEM OPTION
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = isImportant,
                            role = Role.Checkbox,
                            onValueChange = {
                                isImportant = it
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isImportant,
                        onCheckedChange = null
                    )

                    Text(
                        text = "⭐ Mark as Important",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))



        // COMPACT LOCATION INFORMATION SECTION
        Text(
            text = "Where to Find It",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                // GENERAL LOCATION
                TextField(
                    value = location,
                    onValueChange = {
                        location = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("General location")
                    },
                    placeholder = {
                        Text("e.g. Kitchen, bedroom, garage")
                    },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                // EXACT SPOT
                TextField(
                    value = specificPlace,
                    onValueChange = {
                        specificPlace = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Exact spot")
                    },
                    placeholder = {
                        Text("e.g. top drawer, left shelf")
                    },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                // STORAGE CONTAINER
                TextField(
                    value = container,
                    onValueChange = {
                        container = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Storage container")
                    },
                    placeholder = {
                        Text("e.g. blue box, drawer, backpack")
                    },
                    singleLine = true
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))


        // COMPACT ADDITIONAL NOTES SECTION
        Text(
            text = "Additional Notes",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Text(
                    text = "Add any useful details or reminders about this item.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                TextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Notes")
                    },
                    placeholder = {
                        Text("e.g. important details or reminders")
                    },
                    minLines = 4
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))


        Text(
            text = "You can edit or delete this item later.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))


        // SAVE ITEM
        Button(
            onClick = {
                if (name.isBlank()) {
                    nameError = true
                } else {
                    val newItem = Item(
                        name = name.trim(),
                        location = location.trim(),
                        specificPlace = specificPlace.trim(),
                        container = container.trim(),
                        notes = notes.trim(),
                        category = category,
                        isImportant = isImportant
                    )

                    onSave(newItem)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("SAVE ITEM")
        }

        Spacer(modifier = Modifier.height(4.dp))

        // CANCEL / BACK TO HOME
        TextButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("← BACK TO HOME")
        }

        Spacer(modifier = Modifier.height(16.dp))

    }
}



/*
 * ------------------------------------------------------------
 * ITEM DETAILS SCREEN
 * ------------------------------------------------------------
 */


@Composable
fun ItemDetailsScreen(
    modifier: Modifier = Modifier,
    item: Item,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit
) {

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp)
    ) {

        // COMPACT SCREEN HEADER
        Text(
            text = "Item Details",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(12.dp))

        // COMPACT ITEM HEADER CARD
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {

                Text(
                    text = "${getCategoryIcon(item.category)}  ${item.name}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = item.category,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (item.isImportant) {

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "â­  IMPORTANT ITEM",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        // ITEM PHOTO
        if (!item.photoPath.isNullOrBlank()) {

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = rememberAsyncImagePainter(item.photoPath),
                    contentDescription = "Photo of ${item.name}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentScale = ContentScale.Fit
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ITEM INFORMATION
        Text(
            text = "Where to Find It",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {

                // LOCATION
                Text(
                    text = "📍 Location",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = item.location.ifBlank { "Not specified" },
                    style = MaterialTheme.typography.bodyLarge
                )

                // SPECIFIC PLACE
                if (item.specificPlace.isNotBlank()) {

                    Spacer(modifier = Modifier.height(16.dp))

                    HorizontalDivider()

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "📌 Specific Place",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = item.specificPlace,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                // CONTAINER
                if (item.container.isNotBlank()) {

                    Spacer(modifier = Modifier.height(16.dp))

                    HorizontalDivider()

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "📦 Container",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = item.container,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                // NOTES
                if (item.notes.isNotBlank()) {

                    Spacer(modifier = Modifier.height(16.dp))

                    HorizontalDivider()

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "📝 Notes",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // ITEM HISTORY
        Text(
            text = "Item History",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {

                Text(
                    text = "Added",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = formatItemDate(item.createdAt),
                    style = MaterialTheme.typography.bodyLarge
                )

                Spacer(modifier = Modifier.height(10.dp))

                HorizontalDivider()

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Last Updated",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = formatUpdatedDate(item.updatedAt),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // EDIT BUTTON
        Button(
            onClick = onEdit,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("✏️ EDIT ITEM")
        }

        Spacer(modifier = Modifier.height(12.dp))

        // DELETE BUTTON
        Button(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        ) {
            Text("🗑 DELETE ITEM")
        }

        Spacer(modifier = Modifier.height(12.dp))

        // BACK BUTTON
        TextButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("← BACK")
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}



/*
 * ------------------------------------------------------------
 * EDIT ITEM SCREEN
 * ------------------------------------------------------------
 */


@Composable
fun EditItemScreen(
    modifier: Modifier = Modifier,
    item: Item,
    photoUri: Uri?,
    onPickPhoto: () -> Unit,
    onSave: (Item, Uri?, Boolean) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember(item.id) { mutableStateOf(item.name) }
    var editedPhotoPath by remember(item.id) { mutableStateOf(item.photoPath) }
    var removePhoto by remember(item.id) { mutableStateOf(false) }
    var location by remember(item.id) { mutableStateOf(item.location) }
    var specificPlace by remember(item.id) { mutableStateOf(item.specificPlace) }
    var container by remember(item.id) { mutableStateOf(item.container) }
    var notes by remember(item.id) { mutableStateOf(item.notes) }
    var category by remember(item.id) { mutableStateOf(item.category) }
    var isImportant by remember(item.id) { mutableStateOf(item.isImportant) }
    var nameError by remember(item.id) { mutableStateOf(false) }
    var categoryExpanded by remember(item.id) { mutableStateOf(false) }

    val categories = listOf(
        "Documents",
        "Keys",
        "Electronics",
        "Clothing",
        "Tools",
        "Household",
        "Other"
    )

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = 20.dp,
                bottom = 24.dp
            )
    ) {

        // COMPACT SCREEN HEADER
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Edit Item",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Update your item's details and storage location.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // COMPACT PHOTO SECTION
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📷",
                        fontSize = 24.sp
                    )

                    Spacer(modifier = Modifier.padding(horizontal = 6.dp))

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Item Photo",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text(
                            text = "Keep a photo to help recognize this item.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!removePhoto) {
                    when {
                        photoUri != null -> {
                            Spacer(modifier = Modifier.height(10.dp))

                            Image(
                                painter = rememberAsyncImagePainter(photoUri),
                                contentDescription = "New item photo",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentScale = ContentScale.Fit
                            )
                        }

                        !editedPhotoPath.isNullOrBlank() -> {
                            Spacer(modifier = Modifier.height(10.dp))

                            Image(
                                painter = rememberAsyncImagePainter(editedPhotoPath),
                                contentDescription = "Current item photo",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "The current photo will be removed when you save.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        removePhoto = false
                        onPickPhoto()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (photoUri != null || !editedPhotoPath.isNullOrBlank()) {
                            "CHANGE ITEM PHOTO"
                        } else {
                            "CHOOSE ITEM PHOTO"
                        }
                    )
                }

                if (!editedPhotoPath.isNullOrBlank() || photoUri != null) {
                    Spacer(modifier = Modifier.height(6.dp))

                    TextButton(
                        onClick = {
                            removePhoto = true
                            editedPhotoPath = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("REMOVE PHOTO")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))



// ITEM INFORMATION
        Text(
            text = "Item Information",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                TextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Item name")
                    },
                    placeholder = {
                        Text("e.g. Passport, house keys, laptop charger")
                    },
                    isError = nameError,
                    singleLine = true
                )

                if (nameError) {
                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Item name is required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // COMPACT CATEGORY SELECTION
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Category",
                        style = MaterialTheme.typography.titleSmall
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    Box {
                        TextButton(
                            onClick = {
                                categoryExpanded = !categoryExpanded
                            }
                        ) {
                            Text("$category ▼")
                        }

                        DropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = {
                                categoryExpanded = false
                            }
                        ) {
                            categories.forEach { categoryOption ->
                                DropdownMenuItem(
                                    text = {
                                        Text(categoryOption)
                                    },
                                    onClick = {
                                        category = categoryOption
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // ACCESSIBLE IMPORTANT ITEM
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = isImportant,
                            role = Role.Checkbox,
                            onValueChange = {
                                isImportant = it
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isImportant,
                        onCheckedChange = null
                    )

                    Text(
                        text = "⭐ Mark as Important",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))



        // COMPACT LOCATION INFORMATION SECTION
        Text(
            text = "Where to Find It",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                // GENERAL LOCATION
                TextField(
                    value = location,
                    onValueChange = {
                        location = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("General location")
                    },
                    placeholder = {
                        Text("e.g. Kitchen, bedroom, garage")
                    },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                // EXACT SPOT
                TextField(
                    value = specificPlace,
                    onValueChange = {
                        specificPlace = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Exact spot")
                    },
                    placeholder = {
                        Text("e.g. top drawer, left shelf")
                    },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                // STORAGE CONTAINER
                TextField(
                    value = container,
                    onValueChange = {
                        container = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Storage container")
                    },
                    placeholder = {
                        Text("e.g. blue box, drawer, backpack")
                    },
                    singleLine = true
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))



        // COMPACT ADDITIONAL NOTES SECTION
        Text(
            text = "Additional Notes",
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Text(
                    text = "Add any useful details or reminders about this item.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                TextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text("Notes")
                    },
                    placeholder = {
                        Text("e.g. important details or reminders")
                    },
                    minLines = 4
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))



// SAVE CHANGES
        Button(
            onClick = {
                if (name.isBlank()) {
                    nameError = true
                } else {
                    val updatedItem = item.copy(
                        name = name.trim(),
                        location = location.trim(),
                        specificPlace = specificPlace.trim(),
                        container = container.trim(),
                        notes = notes.trim(),
                        category = category,
                        isImportant = isImportant,
                        photoPath = when {
                            removePhoto -> null
                            photoUri != null -> item.photoPath
                            else -> editedPhotoPath
                        },
                        updatedAt = System.currentTimeMillis()
                    )

                    onSave(updatedItem, photoUri, removePhoto)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("SAVE CHANGES")
        }

        Spacer(modifier = Modifier.height(6.dp))

// CANCEL
        TextButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("← CANCEL")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun AboutHelpScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(20.dp)
    ) {
        Spacer(
            modifier = Modifier.height(16.dp)
        )

        Text(
            text = "About & Help",
            fontSize = 28.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Where Did I Put It?",
            fontSize = 20.sp
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "What is this app?",
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Where Did I Put It? helps you remember where you placed your belongings so you can find them quickly later."
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "How to add an item",
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Tap ADD ITEM and enter the item's name, category, location, and any additional details you want to remember."
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "How to find an item",
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Use the search box to search by item name, location, specific place, container, notes, or category."
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "How to edit or delete an item",
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Tap an item to view its details. From there, you can edit the information or delete the item."
        )

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Version",
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Version 1.0"
        )

        Spacer(modifier = Modifier.height(30.dp))

        Button(
            onClick = onBackup,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("💾 BACK UP MY ITEMS")
        }
        Spacer(
            modifier = Modifier.height(12.dp)
        )

        Button(
            onClick = onRestore,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📂 RESTORE MY ITEMS")
        }

        TextButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("← BACK TO HOME")
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}



@Composable
fun PrivacySecurityScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    val biometricManager = remember {
        BiometricManager.from(context)
    }

    val biometricAvailability = remember {
        biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
    }

    val biometricStatus = when (biometricAvailability) {
        BiometricManager.BIOMETRIC_SUCCESS ->
            "Biometric authentication is available."

        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
            "This device does not support biometric authentication."

        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
            "Biometric hardware is currently unavailable."

        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
            "No fingerprint or face is enrolled. Set one up in Android Settings."

        else ->
            "Biometric authentication is currently unavailable."
    }

    val preferences = remember {
        context.getSharedPreferences(
            "where_did_i_put_it_settings",
            Context.MODE_PRIVATE
        )
    }

    var appLockEnabled by remember {
        mutableStateOf(
            preferences.getBoolean("app_lock_enabled", false)
        )
    }

    var biometricEnabled by remember {
        mutableStateOf(
            preferences.getBoolean("biometric_enabled", false)
        )
    }

    var inactivityTimeout by remember {
        mutableLongStateOf(
            preferences.getLong("inactivity_timeout", 30_000L)
        )
    }

    var showPinDialog by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }

    var showRecoveryCodeDialog by remember {
        mutableStateOf(false)
    }

    var generatedRecoveryCode by remember {
        mutableStateOf("")
    }

    var showChangePinDialog by remember { mutableStateOf(false) }

    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmNewPin by remember { mutableStateOf("") }
    var changePinError by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        // Page heading
        Text(
            text = "Privacy & Security",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1769C2)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Manage how your app and personal information are protected.",
            fontSize = 14.sp,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.height(24.dp))

        // APP LOCK AND PIN MANAGEMENT
        Text(
            text = "APP PROTECTION",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF64748B)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFDCEBFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔐", fontSize = 23.sp)
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Lock",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "Require a PIN to access your app.",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }

                    Switch(
                        checked = appLockEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                pin = ""
                                confirmPin = ""
                                pinError = ""
                                showPinDialog = true
                            } else {
                                appLockEnabled = false

                                preferences.edit {
                                    putBoolean("app_lock_enabled", false)
                                }
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (appLockEnabled) {
                        "App Lock is enabled."
                    } else {
                        "App Lock is currently disabled."
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (appLockEnabled) {
                        Color(0xFF16803C)
                    } else {
                        Color.Gray
                    }
                )

                if (appLockEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))

                    TextButton(
                        onClick = {
                            currentPin = ""
                            newPin = ""
                            confirmNewPin = ""
                            changePinError = ""
                            showChangePinDialog = true
                        }
                    ) {
                        Text(
                            text = "CHANGE PIN",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // BIOMETRIC UNLOCK
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFE5F5EC)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("👆", fontSize = 23.sp)
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Biometric Unlock",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "Use fingerprint or face recognition.",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }

                    Switch(
                        checked = biometricEnabled,
                        enabled = appLockEnabled &&
                                biometricAvailability == BiometricManager.BIOMETRIC_SUCCESS,
                        onCheckedChange = { enabled ->
                            biometricEnabled = enabled

                            preferences.edit {
                                putBoolean("biometric_enabled", enabled)
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = biometricStatus,
                    fontSize = 12.sp,
                    color = if (
                        biometricAvailability == BiometricManager.BIOMETRIC_SUCCESS
                    ) {
                        Color(0xFF16803C)
                    } else {
                        Color.Gray
                    }
                )

                if (!appLockEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Enable App Lock first to use biometric unlock.",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // INACTIVITY TIMEOUT
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFFFF0D9)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⏱️", fontSize = 23.sp)
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column {
                        Text(
                            text = "Inactivity Timeout",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "Choose when the app locks automatically.",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                val timeoutOptions = listOf(
                    30_000L to "30 seconds",
                    60_000L to "1 minute",
                    300_000L to "5 minutes"
                )

                timeoutOptions.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = appLockEnabled) {
                                inactivityTimeout = option.first

                                preferences.edit {
                                    putLong("inactivity_timeout", option.first)
                                }
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = inactivityTimeout == option.first,
                            enabled = appLockEnabled,
                            onClick = {
                                inactivityTimeout = option.first

                                preferences.edit {
                                    putLong("inactivity_timeout", option.first)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = option.second,
                            fontSize = 14.sp,
                            color = if (appLockEnabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            }
                        )
                    }
                }

                if (!appLockEnabled) {
                    Text(
                        text = "Enable App Lock to configure the timeout.",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        TextButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("← BACK TO HOME")
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showPinDialog = false
                pin = ""
                confirmPin = ""
                pinError = ""
            },
            title = {
                Text("Create your 6-digit PIN")
            },
            text = {
                Column {
                    Text("Enter a six-digit PIN to protect your app.")

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                pin = it
                                pinError = ""
                            }
                        },
                        label = { Text("Enter PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                confirmPin = it
                                pinError = ""
                            }
                        },
                        label = { Text("Confirm PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        )
                    )

                    if (pinError.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = pinError,
                            color = Color.Red
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when {
                            pin.length != 6 -> {
                                pinError = "Please enter a 6-digit PIN."
                            }

                            confirmPin.length != 6 -> {
                                pinError = "Please confirm your 6-digit PIN."
                            }

                            pin != confirmPin -> {
                                pinError = "The PINs do not match."
                                confirmPin = ""
                            }


                            else -> {
                                // Create the App PIN hash
                                val result = createPinHash(pin)

                                // Generate a unique recovery code
                                generatedRecoveryCode = generateRecoveryCode()

                                // Hash the recovery code for secure storage
                                val recoveryResult = createRecoveryCodeHash(
                                    generatedRecoveryCode
                                )

                                // Save PIN and recovery information
                                preferences.edit {
                                    putString("app_lock_pin_salt", result.first)
                                    putString("app_lock_pin_hash", result.second)

                                    putString("recovery_code_salt", recoveryResult.first)
                                    putString("recovery_code_hash", recoveryResult.second)
                                    putBoolean("recovery_code_used", false)

                                    putBoolean("app_lock_enabled", true)
                                }

                                appLockEnabled = true
                                showPinDialog = false
                                showRecoveryCodeDialog = true

                                pin = ""
                                confirmPin = ""
                                pinError = ""
                            }

                        }
                    }
                ) {
                    Text("SAVE PIN")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPinDialog = false
                        pin = ""
                        confirmPin = ""
                        pinError = ""
                    }
                ) {
                    Text("CANCEL")
                }
            }
        )
    }

    if (showRecoveryCodeDialog) {
        AlertDialog(
            onDismissRequest = {
                // Require the user to acknowledge saving the code.
            },
            title = {
                Text("Your Recovery Code")
            },
            text = {
                Column {
                    Text(
                        "Your App PIN has been created successfully. " +
                                "Save this recovery code somewhere safe."
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = generatedRecoveryCode,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1769C2)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        "You will need this code if you forget your PIN. " +
                                "It cannot be retrieved if you lose it."
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRecoveryCodeDialog = false
                        generatedRecoveryCode = ""
                    }
                ) {
                    Text("I'VE SAVED MY CODE")
                }
            }
        )
    }


    if (showChangePinDialog) {
        AlertDialog(
            onDismissRequest = {
                showChangePinDialog = false
                currentPin = ""
                newPin = ""
                confirmNewPin = ""
                changePinError = ""
            },
            title = {
                Text("Change Your PIN")
            },
            text = {
                Column {
                    Text("Enter your current PIN, then choose a new 6-digit PIN.")

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                currentPin = it
                                changePinError = ""
                            }
                        },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                newPin = it
                                changePinError = ""
                            }
                        },
                        label = { Text("New PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = confirmNewPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                confirmNewPin = it
                                changePinError = ""
                            }
                        },
                        label = { Text("Confirm New PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        )
                    )

                    if (changePinError.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = changePinError,
                            color = Color.Red
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val savedSalt = preferences.getString(
                            "app_lock_pin_salt",
                            null
                        )

                        val savedHash = preferences.getString(
                            "app_lock_pin_hash",
                            null
                        )

                        when {
                            currentPin.length != 6 -> {
                                changePinError = "Enter your current 6-digit PIN."
                            }

                            savedSalt == null || savedHash == null -> {
                                changePinError = "Existing PIN information was not found."
                            }

                            !verifyPin(currentPin, savedSalt, savedHash) -> {
                                changePinError = "Your current PIN is incorrect."
                                currentPin = ""
                            }

                            newPin.length != 6 -> {
                                changePinError = "Enter a new 6-digit PIN."
                            }

                            confirmNewPin.length != 6 -> {
                                changePinError = "Confirm your new PIN."
                            }

                            newPin != confirmNewPin -> {
                                changePinError = "The new PINs do not match."
                                confirmNewPin = ""
                            }

                            newPin == currentPin -> {
                                changePinError = "Your new PIN must be different."
                            }

                            else -> {
                                val result = createPinHash(newPin)

                                preferences.edit {
                                    putString("app_lock_pin_salt", result.first)
                                    putString("app_lock_pin_hash", result.second)
                                }

                                showChangePinDialog = false
                                currentPin = ""
                                newPin = ""
                                confirmNewPin = ""
                                changePinError = ""

                                Toast.makeText(
                                    context,
                                    "PIN changed successfully.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                ) {
                    Text("SAVE NEW PIN")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showChangePinDialog = false
                        currentPin = ""
                        newPin = ""
                        confirmNewPin = ""
                        changePinError = ""
                    }
                ) {
                    Text("CANCEL")
                }
            }
        )
    }
}


@Composable
fun PinVerificationScreen(
    modifier: Modifier = Modifier,
    onUnlockSuccess: () -> Unit
) {
    val context = LocalContext.current

    val activity = context as? FragmentActivity

    val biometricEnabled = remember {
        context.getSharedPreferences(
            "where_did_i_put_it_settings",
            Context.MODE_PRIVATE
        ).getBoolean("biometric_enabled", false)
    }

    val biometricAvailability = remember {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
    }

    val currentOnUnlockSuccess by rememberUpdatedState(onUnlockSuccess)

    val biometricPrompt = remember(activity) {
        activity?.let {
            BiometricPrompt(
                it,
                ContextCompat.getMainExecutor(it),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) {
                        currentOnUnlockSuccess()
                    }
                }
            )
        }
    }

    val preferences = remember {
        context.getSharedPreferences(
            "where_did_i_put_it_settings",
            Context.MODE_PRIVATE
        )
    }

    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    // Recovery code dialog state
    var showRecoveryDialog by remember {mutableStateOf(false)}
    // Recovery code input
    var enteredRecoveryCode by remember {mutableStateOf("")}

    // New PIN after recovery
    var newRecoveryPin by remember {mutableStateOf("")}

    var confirmRecoveryPin by remember {mutableStateOf("")}

    // Recovery error message
    var recoveryError by remember {mutableStateOf("")}

    // Replacement recovery code
    var replacementRecoveryCode by remember {mutableStateOf("")}

    var showReplacementCodeDialog by remember {mutableStateOf(false)}



    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 28.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        // App logo -- Pin Verification
        Image(
            painter = painterResource(id = R.drawable.jrwanix_digital_labs),
            contentDescription = "Where Did I Put It? Logo",
            modifier = Modifier.size(150.dp),
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Where Did I Put It?",
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1769C2)
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "Welcome back",
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF174A7E)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Enter your PIN to continue.",
            fontSize = 14.sp,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.height(22.dp))

        val pinFieldWidth = 220.dp

        OutlinedTextField(
            value = enteredPin,
            onValueChange = { value ->
                if (value.length <= 6 && value.all { it.isDigit() }) {
                    enteredPin = value
                    errorMessage = ""
                }
            },
            label = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("6-digit PIN")
                }
            },
            singleLine = true,
            modifier = Modifier.width(pinFieldWidth),
            shape = RoundedCornerShape(12.dp),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword
            ),
            textStyle = androidx.compose.ui.text.TextStyle(
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                val savedSalt = preferences.getString(
                    "app_lock_pin_salt",
                    null
                )

                val savedHash = preferences.getString(
                    "app_lock_pin_hash",
                    null
                )

                if (savedSalt == null || savedHash == null) {
                    errorMessage =
                        "PIN information not found. Please set up App Lock again."
                } else {
                    val isCorrect = verifyPin(
                        enteredPin,
                        savedSalt,
                        savedHash
                    )

                    if (isCorrect) {
                        enteredPin = ""
                        errorMessage = ""
                        onUnlockSuccess()
                    } else {
                        enteredPin = ""
                        errorMessage = "Incorrect PIN. Please try again."
                    }
                }
            },
            enabled = enteredPin.length == 6,
            modifier = Modifier
                .width(pinFieldWidth)
                .height(50.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = "UNLOCK",
                fontWeight = FontWeight.Bold
            )
        }

        if (
            biometricEnabled &&
            biometricAvailability == BiometricManager.BIOMETRIC_SUCCESS &&
            biometricPrompt != null
        ) {
            TextButton(
                onClick = {
                    val promptInfo = BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Unlock Where Did I Put It?")
                        .setSubtitle("Verify your identity to continue")
                        .setNegativeButtonText("Use PIN instead")
                        .setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_WEAK
                        )
                        .build()

                    biometricPrompt.authenticate(promptInfo)
                }
            ) {
                Text("Or Unlock with fingerprint or face")
            }
        }

        TextButton(
            onClick = {
                enteredRecoveryCode = ""
                newRecoveryPin = ""
                confirmRecoveryPin = ""
                recoveryError = ""
                showRecoveryDialog = true
            }
        ) {
            Text(
                text = "Forgot PIN?",
                color = Color(0xFF1769C2)
            )
        }

        if (errorMessage.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = errorMessage,
                color = Color.Red,
                fontSize = 13.sp
            )
        }
    }

    if (showRecoveryDialog) {
            AlertDialog(
                onDismissRequest = {
                    showRecoveryDialog = false
                    enteredRecoveryCode = ""
                    newRecoveryPin = ""
                    confirmRecoveryPin = ""
                    recoveryError = ""
                },
                title = {
                    Text("Recover App Access")
                },
                text = {
                    Column {
                        Text("Enter your recovery code and create a new 6-digit PIN.")

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = enteredRecoveryCode,
                            onValueChange = {
                                if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                    enteredRecoveryCode = it.uppercase()
                                    recoveryError = ""
                                }
                            },
                            label = { Text("Recovery Code") },
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = newRecoveryPin,
                            onValueChange = {
                                if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                    newRecoveryPin = it
                                    recoveryError = ""
                                }
                            },
                            label = { Text("New 6-digit PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = confirmRecoveryPin,
                            onValueChange = {
                                if (it.length <= 6 && it.all { char -> char.isDigit() }) {
                                    confirmRecoveryPin = it
                                    recoveryError = ""
                                }
                            },
                            label = { Text("Confirm new PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword
                            )
                        )

                        if (recoveryError.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = recoveryError,
                                color = Color.Red
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {

                            // Check whether recovery is temporarily locked
                            val lockoutUntil = preferences.getLong(
                                "recovery_lockout_until",
                                0L
                            )

                            val currentTime = System.currentTimeMillis()

                            if (currentTime < lockoutUntil) {
                                val remainingMinutes =
                                    (lockoutUntil - currentTime + 59_999L) / 60_000L

                                recoveryError =
                                    "Too many incorrect attempts. Please try again in $remainingMinutes minute(s)."

                            } else {

                                // Lockout has expired; reset the failed attempt counter
                                if (lockoutUntil != 0L) {
                                    preferences.edit {
                                        putLong("recovery_lockout_until", 0L)
                                        putInt("recovery_failed_attempts", 0)
                                    }
                                }

                                val savedSalt = preferences.getString(
                                    "recovery_code_salt",
                                    null
                                )

                                val savedHash = preferences.getString(
                                    "recovery_code_hash",
                                    null
                                )

                                val codeAlreadyUsed = preferences.getBoolean(
                                    "recovery_code_used",
                                    false
                                )

                                when {
                                    enteredRecoveryCode.length != 6 -> {
                                        recoveryError = "Enter your complete recovery code."
                                    }

                                    savedSalt == null || savedHash == null -> {
                                        recoveryError = "Recovery information was not found."
                                    }

                                    codeAlreadyUsed -> {
                                        recoveryError = "This recovery code has already been used."
                                    }

                                    !verifyRecoveryCode(
                                        enteredRecoveryCode,
                                        savedSalt,
                                        savedHash
                                    ) -> {

                                        // Count incorrect recovery-code attempts
                                        val failedAttempts = preferences.getInt(
                                            "recovery_failed_attempts",
                                            0
                                        ) + 1

                                        if (failedAttempts >= 3) {

                                            // Lock recovery for five minutes
                                            val lockoutUntil =
                                                System.currentTimeMillis() + (5 * 60 * 1000L)

                                            preferences.edit {
                                                putLong("recovery_lockout_until", lockoutUntil)
                                                putInt("recovery_failed_attempts", 0)
                                            }

                                            recoveryError =
                                                "Too many incorrect attempts. Recovery is locked for 5 minutes."

                                        } else {

                                            preferences.edit {
                                                putInt("recovery_failed_attempts", failedAttempts)
                                            }

                                            recoveryError =
                                                "Invalid recovery code. Attempts remaining: ${3 - failedAttempts}."
                                        }
                                    }

                                    newRecoveryPin.length != 6 -> {
                                        recoveryError = "Enter a new 6-digit PIN."
                                    }

                                    confirmRecoveryPin.length != 6 -> {
                                        recoveryError = "Confirm your new 6-digit PIN."
                                    }

                                    newRecoveryPin != confirmRecoveryPin -> {
                                        recoveryError = "The PINs do not match."
                                        confirmRecoveryPin = ""
                                    }

                                    else -> {
                                        // Create the new PIN hash
                                        val pinResult = createPinHash(newRecoveryPin)

                                        // Generate a replacement recovery code
                                        replacementRecoveryCode = generateRecoveryCode()

                                        // Hash the replacement recovery code
                                        val recoveryResult = createRecoveryCodeHash(
                                            replacementRecoveryCode
                                        )

                                        // Save the new PIN and replacement recovery code
                                        preferences.edit {
                                            putString("app_lock_pin_salt", pinResult.first)
                                            putString("app_lock_pin_hash", pinResult.second)

                                            putString("recovery_code_salt", recoveryResult.first)
                                            putString("recovery_code_hash", recoveryResult.second)
                                            putBoolean("recovery_code_used", false)

                                            // Reset recovery security counters
                                            putInt("recovery_failed_attempts", 0)
                                            putLong("recovery_lockout_until", 0L)
                                        }

                                        // Close recovery form and show replacement code
                                        showRecoveryDialog = false
                                        showReplacementCodeDialog = true

                                        enteredRecoveryCode = ""
                                        newRecoveryPin = ""
                                        confirmRecoveryPin = ""
                                        recoveryError = ""
                                    }
                                }
                            }
                        }
                    ) {
                        Text("RESET PIN")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showRecoveryDialog = false
                            enteredRecoveryCode = ""
                            newRecoveryPin = ""
                            confirmRecoveryPin = ""
                            recoveryError = ""
                        }
                    ) {
                        Text("CANCEL")
                    }
                }
            )
        }


        if (showReplacementCodeDialog) {
            AlertDialog(
                onDismissRequest = {
                    // Keep the dialog open until the user confirms saving the code.
                },
                title = {
                    Text("Your New Recovery Code")
                },
                text = {
                    Column {
                        Text("Your PIN has been reset successfully.")

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = replacementRecoveryCode,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1769C2)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text("Save this new code somewhere safe. Your previous recovery code is no longer valid.")
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showReplacementCodeDialog = false
                            replacementRecoveryCode = ""
                        }
                    ) {
                        Text("I'VE SAVED MY CODE")
                    }
                }
            )
        }

    }


//HELPER FUNCTIONS

private fun createPinHash(pin: String): Pair<String, String> {
    val salt = ByteArray(16)
    SecureRandom().nextBytes(salt)

    val spec = PBEKeySpec(
        pin.toCharArray(),
        salt,
        120_000,
        256
    )

    val hash = SecretKeyFactory
        .getInstance("PBKDF2WithHmacSHA1")
        .generateSecret(spec)
        .encoded

    spec.clearPassword()

    return Pair(
        Base64.encodeToString(salt, Base64.NO_WRAP),
        Base64.encodeToString(hash, Base64.NO_WRAP)
    )
}

private fun verifyPin(
    pin: String,
    savedSalt: String,
    savedHash: String
): Boolean {
    val salt = Base64.decode(savedSalt, Base64.NO_WRAP)
    val expectedHash = Base64.decode(savedHash, Base64.NO_WRAP)

    val spec = PBEKeySpec(
        pin.toCharArray(),
        salt,
        120_000,
        256
    )

    val actualHash = SecretKeyFactory
        .getInstance("PBKDF2WithHmacSHA1")
        .generateSecret(spec)
        .encoded

    spec.clearPassword()

    return java.security.MessageDigest.isEqual(
        expectedHash,
        actualHash
    )
}

private fun generateRecoveryCode(): String {
    val random = SecureRandom()

    return (1..6)
        .map { random.nextInt(10).toString() }
        .joinToString("")
}

private fun createRecoveryCodeHash(
    recoveryCode: String
): Pair<String, String> {

    val salt = ByteArray(16)
    SecureRandom().nextBytes(salt)

    val normalizedCode = recoveryCode
        .replace("-", "")
        .uppercase()

    val codeBytes = normalizedCode.toByteArray(Charsets.UTF_8)
    val hashInput = salt + codeBytes

    val hash = java.security.MessageDigest
        .getInstance("SHA-256")
        .digest(hashInput)

    return Pair(
        Base64.encodeToString(salt, Base64.NO_WRAP),
        Base64.encodeToString(hash, Base64.NO_WRAP)
    )
}

private fun verifyRecoveryCode(
    recoveryCode: String,
    savedSalt: String,
    savedHash: String
): Boolean {

    return try {
        val salt = Base64.decode(savedSalt, Base64.NO_WRAP)
        val expectedHash = Base64.decode(savedHash, Base64.NO_WRAP)

        val normalizedCode = recoveryCode
            .replace("-", "")
            .trim()
            .uppercase()

        val codeBytes = normalizedCode.toByteArray(Charsets.UTF_8)
        val hashInput = salt + codeBytes

        val actualHash = java.security.MessageDigest
            .getInstance("SHA-256")
            .digest(hashInput)

        java.security.MessageDigest.isEqual(
            expectedHash,
            actualHash
        )
    } catch (e: Exception) {
        false
    }
}

