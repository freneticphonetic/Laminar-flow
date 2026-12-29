package com.example.engine

/** Project defaults remain separate from persistent runtime values. */
object VariablePersistence {
  fun changed(project:WorkshopProject,state:RuntimeState):Boolean=project.variables.any{it.persistent && state.variables[it.name]!=null && state.variables[it.name]!=(it.storedValue?:it.initialValue)}
  fun merge(project:WorkshopProject,state:RuntimeState):WorkshopProject=project.copy(variables=project.variables.map{v->
    if(v.persistent && state.variables.containsKey(v.name)) v.copy(storedValue=state.variables[v.name]) else v
  })
}
