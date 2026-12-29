package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.theme.WorkshopSurface
import org.json.JSONArray
import org.json.JSONObject

@Composable internal fun WorkshopAboutDialog(onDismiss:()->Unit) {
  var section by remember{mutableStateOf("About")}
  var selected by remember{mutableStateOf<JSONObject?>(null)}
  val context=LocalContext.current
  val index=remember { runCatching{JSONArray(context.assets.open("licenses/index.json").bufferedReader().use{it.readText()})}.getOrElse{JSONArray()} }
  val entries=remember(index){List(index.length()){index.getJSONObject(it)}}
  val component=selected
  val details=remember(component){
    component?.let{c->buildString{
      appendLine(c.optString("coordinate"))
      appendLine(c.optString("project")); appendLine(c.optString("scm"))
      val lic=c.optJSONArray("licenses")?:JSONArray()
      for(i in 0 until lic.length()){val l=lic.getJSONObject(i);appendLine(l.optString("name"));appendLine(l.optString("url"))}
      val refs=c.optJSONArray("notices")?:JSONArray()
      if(refs.length()==0)appendLine("No full license text was found in the resolved artifact inventory; consult upstream license metadata.")
      val seen=mutableSetOf<String>()
      for(i in 0 until refs.length()){
        val r=refs.getJSONObject(i);val sha=r.optString("sha256")
        if(seen.add(sha)&&sha.matches(Regex("[0-9a-f]{64}"))){
          appendLine();appendLine(r.optString("name"))
          appendLine(runCatching{context.assets.open("licenses/text/$sha.txt").bufferedReader().use{it.readText()}}.getOrElse{"Notice text unavailable."})
        }
      }
    }}
  }
  AlertDialog(onDismissRequest=onDismiss,containerColor=WorkshopSurface,
    title={Text(if(section=="About")"About Workshop" else if(component!=null) "Component license" else section)},
    text={
      if(section=="Open-source licenses" && component==null){
        LazyColumn(Modifier.heightIn(max=440.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
          item{Text("Resolved runtime dependencies and bundled tooling. Select a component for license metadata and collected upstream notices.")}
          items(entries){entry->TextButton(onClick={selected=entry},modifier=Modifier.fillMaxWidth()){Text(entry.optString("coordinate"))}}
          if(entries.isEmpty())item{Text("No indexed notices available.")}
        }
      }else Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
        when(section){
          "About"->{Text("Workshop 0.1.6",style=MaterialTheme.typography.titleLarge);Text("Frenetic Research");Text("Local-first software authoring for Android.")
            TextButton(onClick={section="Credits"}){Text("Credits")}
            TextButton(onClick={section="Open-source licenses"}){Text("Open-source licenses")}
          }
          "Credits"->{
            Text("Alexandria (Alex)",style=MaterialTheme.typography.titleMedium)
            Text("Project conception and direction; interaction design and requirements; independent application authoring, device testing and field feedback.")
            Text("Calliope (ChatGPT)",style=MaterialTheme.typography.titleMedium)
            Text("AI-assisted architecture, software implementation, integration, regression testing and technical documentation.")
            Text("Open-source contributors",style=MaterialTheme.typography.titleMedium)
            Text("Independent upstream libraries and tools are credited separately under Open-source licenses. Architectural references are not bundled dependencies.")
          }
          else->Text(details.orEmpty(),style=MaterialTheme.typography.bodySmall)
        }
      }
    },confirmButton={TextButton(onClick={if(component!=null)selected=null else if(section=="About")onDismiss() else section="About"}){Text(if(section=="About")"Close" else "Back")}})
}
