package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.source.*
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SourceRepositoryScreen(project: SourceProject, store: SourceRepositoryStore, onBack: () -> Unit) {
  val context=LocalContext.current
  val scope=rememberCoroutineScope()
  var directory by remember(project.id) { mutableStateOf("") }
  var activePath by remember(project.id) { mutableStateOf<String?>(null) }
  var original by remember(project.id) { mutableStateOf("") }
  var draft by remember(project.id) { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var message by remember { mutableStateOf("") }
  var showDiscard by remember { mutableStateOf(false) }
  var showBuild by remember { mutableStateOf(false) }
  var apkReady by remember(project.id) { mutableStateOf(project.apk.isFile) }
  var tab by remember { mutableStateOf("Files") }
  var search by remember { mutableStateOf("") }
  val dirty = activePath != null && draft != original
  val goBack = {
    if (!busy) {
      if (dirty) showDiscard=true
      else if(activePath!=null) activePath=null
      else if(directory.isNotEmpty()) directory=directory.substringBeforeLast('/',"")
      else onBack()
    }
  }
  BackHandler { goBack() }
  val archiveLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
    if(uri!=null){busy=true; scope.launch {
      try { withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri)?.use { store.export(project,it) } ?: error("Cannot open destination")} ;message="Source archive exported"}
      catch(e:Exception){message=e.message?:"Export failed"}finally{busy=false}
    }}
  }
  val apkLauncher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) { uri ->
    if(uri!=null){busy=true; scope.launch {
      try{withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri)?.use { dest -> project.apk.inputStream().use { it.copyTo(dest) } } ?: error("Cannot open destination")};message="APK exported"}
      catch(e:Exception){message=e.message?:"Export failed"}finally{busy=false}
    }}
  }
  val sanitized=project.name.replace(Regex("[^A-Za-z0-9_-]+"),"_").ifBlank{"project"}
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
    Row(verticalAlignment=Alignment.CenterVertically) {
      TextButton(enabled=!busy,onClick={goBack()}){Text("‹ Back")}
      Column(Modifier.weight(1f)){Text(project.name,style=MaterialTheme.typography.titleLarge);Text("Android source project",color=WorkshopViolet,style=MaterialTheme.typography.labelSmall)}
      if(activePath!=null) Button(enabled=dirty&&!busy,onClick={
        busy=true;val path=activePath!!;val text=draft
        scope.launch{
          try{withContext(Dispatchers.IO){store.saveText(project,path,text)};original=text;apkReady=false;message="Saved source edit"}
          catch(e:Exception){message=e.message?:"Save failed"}finally{busy=false}
        }
      }){Text("Save")}
    }
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(message.isNotBlank()) Surface(color=WorkshopCardElevated,shape=MaterialTheme.shapes.medium) {
      Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically){
        Text(message,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
        TextButton(onClick={message=""}){Text("Dismiss")}
      }
    }
    if(activePath!=null) {
      Text(activePath!!, style=MaterialTheme.typography.labelSmall, color=WorkshopViolet)
      OutlinedTextField(value=draft,onValueChange={draft=it},enabled=!busy,
        modifier=Modifier.weight(1f).fillMaxWidth(),textStyle=MaterialTheme.typography.bodySmall.copy(fontFamily=FontFamily.Monospace),
        label={Text("Source (UTF-8)")})
    } else {
      Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        listOf("Files","Build & export").forEach{ t -> FilterChip(selected=tab==t,onClick={tab=t},label={Text(t)},enabled=!busy) }
      }
      if(tab=="Files"){
        Text(if(directory.isBlank()) "Repository /" else "Repository / $directory",color=WorkshopTextSecondary,style=MaterialTheme.typography.labelMedium)
        OutlinedTextField(value=search,onValueChange={search=it},label={Text("Filter this folder")},singleLine=true,modifier=Modifier.fillMaxWidth())
        val files=remember(project.id,directory,search,original){
          runCatching{SourceArchive.resolve(project.source,directory).listFiles().orEmpty().filter{it.name.contains(search,true)}.sortedWith(compareBy<File>{!it.isDirectory}.thenBy{it.name.lowercase()})}.getOrDefault(emptyList())
        }
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)){
          if(directory.isNotBlank()) item { TextButton(enabled=!busy,onClick={directory=directory.substringBeforeLast('/',"");search=""}){Text("↑ Parent folder")} }
          items(files,key={it.absolutePath}){ file ->
            Surface(Modifier.fillMaxWidth().clickable(enabled=!busy){
              if(file.isDirectory){directory=SourceArchive.relative(project.source,file);search=""}
              else {scope.launch{
                try{val text=withContext(Dispatchers.IO){SourceArchive.readText(file)};original=text;draft=text;activePath=SourceArchive.relative(project.source,file)}
                catch(e:Exception){message=e.message?:"Cannot open file"}
              }}
            },color=WorkshopCard,shape=MaterialTheme.shapes.small){
              Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(if(file.isDirectory)"▸" else "·",color=WorkshopViolet)
                Spacer(Modifier.width(10.dp));Text(file.name,Modifier.weight(1f))
                if(!file.isDirectory)Text("${file.length()/1024} KB",style=MaterialTheme.typography.labelSmall,color=WorkshopTextSecondary)
              }
            }
          }
        }
      } else {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
          Text("Local Java build",style=MaterialTheme.typography.titleMedium,color=WorkshopViolet)
          Text("Compile Java, generate DEX, package and sign on this device. No desktop or cloud compiler. Initial profile: one programmatic Java Activity, Java 8 subset (no lambdas), Android framework APIs only, no custom resources, permissions, Kotlin or Gradle dependencies.")
          Text("The original repository is preserved. The builder generates a separate APK with a Workshop package identity and a minimal manifest. Gradle scripts are never executed.")
          Button(onClick={showBuild=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Build Android APK")}
          OutlinedButton(onClick={apkLauncher.launch("$sanitized.apk")},enabled=apkReady&&!busy,modifier=Modifier.fillMaxWidth()){Text("Export built APK")}
          OutlinedButton(onClick={archiveLauncher.launch("$sanitized.zip")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Export source archive")}
          Text(if(apkReady)"Verified APK ready to export." else "Build an APK to enable export.",color=WorkshopTextSecondary)
          Text("Gradle root: ${project.gradleRoot.ifBlank{"/"}}",style=MaterialTheme.typography.labelMedium)
        }
      }
    }
  }
  if(showDiscard) AlertDialog(onDismissRequest={showDiscard=false},title={Text("Discard unsaved changes?")},text={Text("Your stored source file will not change.")},
    confirmButton={TextButton(onClick={showDiscard=false;activePath=null;draft=""}){Text("Discard")}},
    dismissButton={TextButton(onClick={showDiscard=false}){Text("Continue editing")}})
  if(showBuild) AlertDialog(onDismissRequest={showBuild=false},title={Text("Build locally?")},text={Text("Only the supported Java profile will compile. No imported code is executed inside Workshop; only the standalone APK contains it. The generated manifest and package identity differ from the original.")},
    confirmButton={Button(onClick={
      showBuild=false;busy=true;message="Compiling Java and generating DEX…"
      scope.launch{
        try{withContext(Dispatchers.IO){store.build(project)};apkReady=true;message="APK built and signature verified"}
        catch(e:Throwable){message=(e.message?:e.javaClass.simpleName).takeLast(4000);apkReady=project.apk.isFile}
        finally{busy=false}
      }
    }){Text("Build")}},dismissButton={TextButton(onClick={showBuild=false}){Text("Cancel")}})
}
