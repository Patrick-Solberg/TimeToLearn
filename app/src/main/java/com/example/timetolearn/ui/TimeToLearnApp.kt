package com.example.timetolearn.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.timetolearn.data.NodeType
import com.example.timetolearn.navigation.Routes
import com.example.timetolearn.repository.MoveTargetItem
import com.example.timetolearn.repository.NodeItem
import com.example.timetolearn.repository.SessionItem
import com.example.timetolearn.viewmodel.MainViewModel
import java.util.Calendar

private fun NavController.navigateToTimerSingleTop() {
    navigate(Routes.TIMER) {
        launchSingleTop = true
    }
}

@Composable
fun TimeToLearnApp(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val message by viewModel.message.collectAsState()
    val activeTimer by viewModel.activeTimer.collectAsState()
    val backStack by navController.currentBackStackEntryAsState()

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }

    LaunchedEffect(activeTimer, backStack?.destination?.route) {
        if (activeTimer != null && backStack?.destination?.route != Routes.TIMER) {
            // Avoid stacking multiple TIMER destinations; each extra screen ran its own tick loop.
            navController.navigateToTimerSingleTop()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF12345E), Color(0xFF071A33))
                )
            )
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.ROOT,
            modifier = Modifier.padding(padding)
        ) {
            composable(Routes.ROOT) {
                GroupScreen(
                    parentId = null,
                    navController = navController,
                    viewModel = viewModel
                )
            }
            composable(
                route = Routes.GROUP,
                arguments = listOf(navArgument("groupId") { type = NavType.LongType })
            ) { entry ->
                GroupScreen(
                    parentId = entry.arguments?.getLong("groupId"),
                    navController = navController,
                    viewModel = viewModel
                )
            }
            composable(
                route = Routes.SKILL,
                arguments = listOf(navArgument("skillId") { type = NavType.LongType })
            ) { entry ->
                SkillScreen(
                    skillId = entry.arguments?.getLong("skillId") ?: return@composable,
                    navController = navController,
                    viewModel = viewModel
                )
            }
            composable(Routes.TIMER) {
                ActiveTimerScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupScreen(
    parentId: Long?,
    navController: androidx.navigation.NavHostController,
    viewModel: MainViewModel
) {
    val nodes by remember(parentId) { viewModel.observeChildren(parentId) }.collectAsState(initial = emptyList())
    val title by produceState(initialValue = "Time To Learn", parentId) {
        value = if (parentId == null) {
            "Time To Learn"
        } else {
            viewModel.getNodeName(parentId)
        }
    }
    var addMenuOpen by remember { mutableStateOf(false) }
    var createDialogType by remember { mutableStateOf<NodeType?>(null) }
    var editNodeId by remember { mutableStateOf<Long?>(null) }
    var deleteNodeId by remember { mutableStateOf<Long?>(null) }
    var moveNodeId by remember { mutableStateOf<Long?>(null) }
    var appMenuOpen by remember { mutableStateOf(false) }
    val appBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(rememberTopAppBarState())
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportData(uri)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importData(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    if (parentId != null) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (parentId != null) {
                        IconButton(onClick = { editNodeId = parentId }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit group")
                        }
                        IconButton(onClick = { deleteNodeId = parentId }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete group")
                        }
                    }
                    Box {
                        IconButton(onClick = { appMenuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More actions")
                        }
                        DropdownMenu(
                            expanded = appMenuOpen,
                            onDismissRequest = { appMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Export data") },
                                leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                                onClick = {
                                    appMenuOpen = false
                                    exportLauncher.launch("timetolearn-export.json")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import data") },
                                leadingIcon = { Icon(Icons.Default.FileUpload, contentDescription = null) },
                                onClick = {
                                    appMenuOpen = false
                                    importLauncher.launch(arrayOf("application/json", "text/*"))
                                }
                            )
                        }
                    }
                },
                scrollBehavior = appBarScrollBehavior
            )
        },
        floatingActionButton = {
            Box {
                FloatingActionButton(onClick = { addMenuOpen = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add")
                }
                DropdownMenu(expanded = addMenuOpen, onDismissRequest = { addMenuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("New Group") },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                        onClick = {
                            createDialogType = NodeType.GROUP
                            addMenuOpen = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New Skill") },
                        leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                        onClick = {
                            createDialogType = NodeType.SKILL
                            addMenuOpen = false
                        }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.Top
        ) {
            items(nodes, key = { it.id }) { node ->
                NodeRow(
                    node = node,
                    onClick = {
                        if (node.type == NodeType.GROUP) {
                            navController.navigate(Routes.group(node.id))
                        } else {
                            navController.navigate(Routes.skill(node.id))
                        }
                    },
                    onEdit = { editNodeId = node.id },
                    onDelete = { deleteNodeId = node.id },
                    onMove = { moveNodeId = node.id }
                )
            }
        }
    }

    if (createDialogType != null) {
        NodeNameDialog(
            title = if (createDialogType == NodeType.GROUP) "Create Group" else "Create Skill",
            initialName = "",
            onDismiss = { createDialogType = null },
            onConfirm = { name ->
                if (createDialogType == NodeType.GROUP) {
                    viewModel.createGroup(parentId, name)
                } else {
                    viewModel.createSkill(parentId, name)
                }
                createDialogType = null
            }
        )
    }

    if (editNodeId != null) {
        val id = editNodeId ?: 0L
        var nodeName by remember(id) { mutableStateOf("") }
        LaunchedEffect(id) {
            nodeName = viewModel.getNodeName(id)
        }
        NodeNameDialog(
            title = "Edit",
            initialName = nodeName,
            onDismiss = { editNodeId = null },
            onConfirm = { newName ->
                viewModel.renameNode(id, newName)
                editNodeId = null
            }
        )
    }

    if (deleteNodeId != null) {
        val id = deleteNodeId ?: 0L
        ConfirmDialog(
            title = "Delete item?",
            body = "This will delete the selected item and all children/sessions.",
            onDismiss = { deleteNodeId = null },
            onConfirm = {
                viewModel.deleteNodeCascade(id)
                deleteNodeId = null
                if (parentId == id) {
                    navController.popBackStack()
                }
            }
        )
    }

    if (moveNodeId != null) {
        val id = moveNodeId ?: 0L
        val moveTargets by produceState(initialValue = emptyList<MoveTargetItem>(), id) {
            value = viewModel.getMoveTargets(id)
        }
        val currentParentId by produceState<Long?>(initialValue = null, id) {
            value = viewModel.getNodeParentId(id)
        }
        MoveNodeDialog(
            targets = moveTargets,
            currentParentId = currentParentId,
            onDismiss = { moveNodeId = null },
            onConfirm = { destinationId ->
                viewModel.moveNode(id, destinationId)
                moveNodeId = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NodeRow(
    node: NodeItem,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0x0FFFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onEdit)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.TopStart) {
                Icon(
                    imageVector = if (node.type == NodeType.GROUP) Icons.Default.Folder else Icons.Default.School,
                    contentDescription = null
                )
                if (node.isDone) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Done",
                        tint = Color(0xFF90EE90),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = node.name, style = MaterialTheme.typography.titleMedium)
                if (node.type == NodeType.GROUP) {
                    Text(
                        text = "${node.childCount} items",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.LightGray
                    )
                }
                Text(
                    text = formatHoursMinutes(node.minutes),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Move to...") },
                        leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onMove()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
        HorizontalDivider(color = Color(0x66FFFFFF))
    }
}

@Composable
private fun MoveNodeDialog(
    targets: List<MoveTargetItem>,
    currentParentId: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long?) -> Unit
) {
    var selectedTargetId by remember(targets, currentParentId) { mutableStateOf(currentParentId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to...") },
        text = {
            Column {
                targets.forEach { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedTargetId = target.id }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedTargetId == target.id,
                            onClick = { selectedTargetId = target.id }
                        )
                        Text(target.name)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedTargetId) },
                enabled = targets.isNotEmpty()
            ) {
                Text("Move")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SkillScreen(
    skillId: Long,
    navController: androidx.navigation.NavHostController,
    viewModel: MainViewModel
) {
    val sessions by remember(skillId) { viewModel.observeSessions(skillId) }.collectAsState(initial = emptyList())
    val skillDone by remember(skillId) { viewModel.observeSkillDone(skillId) }.collectAsState(initial = false)
    val title by produceState(initialValue = "...", skillId) { value = viewModel.getNodeName(skillId) }
    var selectedSessionId by remember { mutableStateOf<Long?>(null) }
    var createDialogOpen by remember { mutableStateOf(false) }
    var editDialogSessionId by remember { mutableStateOf<Long?>(null) }
    var deleteDialogSessionId by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.setSkillDone(skillId, !skillDone) }) {
                        Icon(
                            imageVector = if (skillDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (skillDone) "Mark as not done" else "Mark as done",
                            tint = if (skillDone) Color(0xFF90EE90) else Color.White
                        )
                    }
                    IconButton(onClick = { createDialogOpen = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Manual session")
                    }
                    IconButton(onClick = {
                        selectedSessionId?.let { editDialogSessionId = it }
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit session")
                    }
                    IconButton(onClick = {
                        selectedSessionId?.let { deleteDialogSessionId = it }
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete session")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                viewModel.startTimer(skillId)
                navController.navigateToTimerSingleTop()
            }) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Start timer")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            items(sessions, key = { it.id }) { session ->
                SessionRow(
                    session = session,
                    selected = selectedSessionId == session.id,
                    onClick = { selectedSessionId = session.id }
                )
            }
        }
    }

    if (createDialogOpen) {
        SessionDialog(
            title = "Create new Session",
            initialStart = System.currentTimeMillis(),
            initialEnd = System.currentTimeMillis(),
            onDismiss = { createDialogOpen = false },
            onConfirm = { start, end ->
                viewModel.createSession(skillId, start, end)
                createDialogOpen = false
            }
        )
    }

    if (editDialogSessionId != null) {
        val session = sessions.firstOrNull { it.id == editDialogSessionId }
        if (session != null) {
            SessionDialog(
                title = "Edit Session",
                initialStart = session.startEpochMillis,
                initialEnd = session.endEpochMillis,
                onDismiss = { editDialogSessionId = null },
                onConfirm = { start, end ->
                    viewModel.updateSession(session.id, start, end)
                    editDialogSessionId = null
                }
            )
        }
    }

    if (deleteDialogSessionId != null) {
        ConfirmDialog(
            title = "Delete session?",
            body = "This session will be permanently removed.",
            onDismiss = { deleteDialogSessionId = null },
            onConfirm = {
                viewModel.deleteSession(deleteDialogSessionId ?: return@ConfirmDialog)
                deleteDialogSessionId = null
                selectedSessionId = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionRow(
    session: SessionItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .combinedClickable(onClick = onClick, onLongClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) Color(0x552DA8D8) else Color(0x0FFFFFFF)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(formatDateTime(session.startEpochMillis), style = MaterialTheme.typography.titleMedium)
                Text(formatDateTime(session.endEpochMillis), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = formatHoursMinutes(session.minutes),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
        Divider(color = Color(0x66FFFFFF))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveTimerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    BackHandler(enabled = true) {
        // Block navigation while timer is active.
    }

    val activeTimer by viewModel.activeTimer.collectAsState()
    val elapsedMillis by viewModel.activeElapsedMillis.collectAsState()
    val skillName by produceState(initialValue = "Timer", activeTimer?.skillId) {
        val active = activeTimer
        if (active != null) value = viewModel.getNodeName(active.skillId)
    }

    if (activeTimer == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(skillName) },
                windowInsets = WindowInsets(0, 0, 0, 0)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = formatElapsed(elapsedMillis),
                style = MaterialTheme.typography.displayLarge
            )
            Spacer(modifier = Modifier.height(32.dp))
            FloatingActionButton(onClick = { viewModel.stopTimerAndCreateSession() }) {
                Icon(Icons.Default.Stop, contentDescription = "Stop")
            }
        }
    }
}

@Composable
private fun NodeNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(modifier = Modifier.size(6.dp))
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SessionDialog(
    title: String,
    initialStart: Long,
    initialEnd: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit
) {
    val context = LocalContext.current
    var start by remember(initialStart) { mutableLongStateOf(initialStart) }
    var end by remember(initialEnd) { mutableLongStateOf(initialEnd) }

    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(16.dp))
                TextButton(onClick = {
                    pickDateTime(context, start) { start = it }
                }) {
                    Text("From: ${formatDateTime(start)}")
                }
                TextButton(onClick = {
                    pickDateTime(context, end) { end = it }
                }) {
                    Text("To: ${formatDateTime(end)}")
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = { onConfirm(start, end) }) { Text("OK") }
                }
            }
        }
    }
}

private fun pickDateTime(
    context: android.content.Context,
    currentMillis: Long,
    onPicked: (Long) -> Unit
) {
    val calendar = Calendar.getInstance().apply { timeInMillis = currentMillis }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            val next = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, calendar.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, calendar.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    next.set(Calendar.HOUR_OF_DAY, hour)
                    next.set(Calendar.MINUTE, minute)
                    onPicked(next.timeInMillis)
                },
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                true
            ).show()
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    ).show()
}

