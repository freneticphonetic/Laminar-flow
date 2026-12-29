package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.engine.CapabilityRegistry
import com.example.engine.WorkshopProject

/** Native visual expression construction using existing expression representation.
 * Text is still available for advanced editing, but not required to insert values/functions. */
@Composable
internal fun VisualExpressionField(project:WorkshopProject,value:String,onValue:(String)->Unit,label:String) {
  var picker by remember{mutableStateOf(false)}
  var editingText by remember{mutableStateOf(false)}
  Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
    Text(label,style=MaterialTheme.typography.labelMedium)
    OutlinedButton(onClick={picker=true},modifier=Modifier.fillMaxWidth()){
      Text(value.ifBlank{"Choose or compose value"},modifier=Modifier.weight(1f))
    }
    TextButton(onClick={editingText=!editingText}){Text(if(editingText)"Hide expression text" else "Edit expression text")}
    if(editingText) OutlinedTextField(value,onValue,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true)
  }
  if(picker) ExpressionPicker(project,value,{picker=false},{onValue(it);picker=false})
}

private data class ExpressionOperation(val label:String,val code:String,val slots:List<String>,val infix:Boolean=false)
private val operations=listOf(
  ExpressionOperation("Add (+)","+",listOf("Left","Right"),true),
  ExpressionOperation("Subtract (−)","-",listOf("Left","Right"),true),
  ExpressionOperation("Multiply (×)","*",listOf("Left","Right"),true),
  ExpressionOperation("Divide (÷)","/",listOf("Left","Right"),true),
  ExpressionOperation("Equals","eq",listOf("Left","Right")),
  ExpressionOperation("Greater than","gt",listOf("Left","Right")),
  ExpressionOperation("Less than","lt",listOf("Left","Right")),
  ExpressionOperation("And","and",listOf("Boolean","Boolean")),
  ExpressionOperation("Or","or",listOf("Boolean","Boolean")),
  ExpressionOperation("Not","not",listOf("Boolean")),
  ExpressionOperation("Absolute value","abs",listOf("Number")),
  ExpressionOperation("Distance","distance",listOf("X1","Y1","X2","Y2")),
  ExpressionOperation("Record field","recordfield",listOf("Record ID","Field name")),
  ExpressionOperation("Record count","count",listOf("Data type")),
  ExpressionOperation("JSON path","jsonPath",listOf("JSON text","Path (e.g. a.b[0])")),
  ExpressionOperation("If / else","ifExpr",listOf("Condition","When true","When false")),
  ExpressionOperation("Concatenate","concat",listOf("First","Second")),
  ExpressionOperation("Contains","contains",listOf("Text","Search")),
  ExpressionOperation("Length","len",listOf("Text or JSON")),
  ExpressionOperation("Uppercase","upper",listOf("Text")),
  ExpressionOperation("Lowercase","lower",listOf("Text")),
  ExpressionOperation("Trim","trim",listOf("Text")),
  ExpressionOperation("Clamp","clamp",listOf("Value","Min","Max")),
  ExpressionOperation("Floor","floor",listOf("Number")),
  ExpressionOperation("Ceil","ceil",listOf("Number")),
  ExpressionOperation("Sine (deg)","sin",listOf("Degrees")),
  ExpressionOperation("Cosine (deg)","cos",listOf("Degrees")),
  ExpressionOperation("Format time","formatTime",listOf("Milliseconds")),
  ExpressionOperation("Stored value","kv",listOf("Key","Default")),
  ExpressionOperation("Round","round",listOf("Number")),
  ExpressionOperation("Random","random",listOf("Min","Max")),
)
@Composable
private fun ExpressionPicker(project:WorkshopProject,initial:String,onDismiss:()->Unit,onApply:(String)->Unit,depth:Int=0){
  var search by remember{mutableStateOf("")}
  var op by remember{mutableStateOf<ExpressionOperation?>(null)}
  var values by remember{mutableStateOf(listOf(initial.removePrefix("=")))}
  var slot by remember{mutableStateOf(0)}
  var literal by remember{mutableStateOf("")}
  var error by remember{mutableStateOf("")}
  var nested by remember{mutableStateOf(false)}
  val selected=op
  fun place(v:String){values=values.mapIndexed{i,old->if(i==slot)v else old};error=""}
  AlertDialog(onDismissRequest=onDismiss,title={Text("Build expression")},text={
    Column(Modifier.heightIn(max=420.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
      Text("Operation")
      Row(Modifier.horizontalScroll(rememberScrollState())){
        FilterChip(selected=op==null,onClick={op=null;values=listOf(values.firstOrNull().orEmpty());slot=0},label={Text("Single value")})
        operations.forEach{operation->FilterChip(selected=op==operation,onClick={op=operation;values=List(operation.slots.size){i->if(i==0)values.firstOrNull().orEmpty() else ""};slot=0},label={Text(operation.label)})}
      }
      values.forEachIndexed{i,v->
        FilterChip(selected=slot==i,onClick={slot=i},label={Text("${selected?.slots?.get(i)?:"Value"}: ${v.ifBlank{"choose"}}")})
      }
      if(depth<5) TextButton(onClick={nested=true}){Text("Compose nested value in selected input")}
      OutlinedTextField(search,{search=it},label={Text("Find a value")},singleLine=true,modifier=Modifier.fillMaxWidth())
      val operands=CapabilityRegistry.operands(project)+project.objects.filter{it.kind==com.example.engine.ObjectKind.RECORD_LIST}.map{CapabilityRegistry.Operand("${it.id}.value","${it.name}: selected record ID",CapabilityRegistry.ValueType.RECORD_ID)}
      operands.filter{it.label.contains(search,true)||it.expression.contains(search,true)}.take(50).forEach{operand->
        TextButton(onClick={place(operand.expression)}){Text("${operand.label} · ${operand.type.name.lowercase()}")}
      }
      project.tables.filter{it.name.contains(search,true)}.forEach{table->TextButton(onClick={place("\"${table.id}\"")}){Text("Data type: ${table.name}")}}
      OutlinedTextField(literal,{literal=it},label={Text("Literal value")},singleLine=true,modifier=Modifier.fillMaxWidth())
      Row{
        TextButton(onClick={if(literal.toDoubleOrNull()?.isFinite()==true)place(literal) else error="Enter a finite number"}){Text("Use number")}
        TextButton(onClick={if(!literal.contains('"')) place("\"$literal\"") else error="Text with quotes requires advanced editing"}){Text("Use text")}
      }
      if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
  },confirmButton={Button(onClick={
    if(values.any{it.isBlank()})error="Choose a value for each input."
    else onApply(if(selected==null)values.first() else if(selected.infix)"(${values[0]}) ${selected.code} (${values[1]})" else "${selected.code}(${values.joinToString(", ")})")
  }){Text("Use expression")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
  if(nested) ExpressionPicker(project,values.getOrNull(slot).orEmpty(),{nested=false},{place(it);nested=false},depth+1)
}
