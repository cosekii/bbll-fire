package com.xx.blbl.model.interaction

import java.io.Serializable

class InteractionInfo : Serializable {
    var graph_version: String? = ""
}

class InteractionModel : Serializable {
    var edges: InteractionEdgeModel? = null
    var hidden_vars: List<InteractionVariableModel>? = null
    var story_list: List<InteractionStoryModel>? = null
}

class InteractionStoryModel : Serializable {
    var cid: Long = 0
    var start_pos: Long = 0
}

class InteractionVariableModel : Serializable {
    var is_show: Int = 0
    var value: Float = 0f
    var id_v2: String? = ""
    var name: String? = ""
}

class InteractionEdgeModel : Serializable {
    var dimension: InteractionEdgeDimensionModel? = null
    var questions: List<InteractionEdgeQuestionModel>? = null
}

class InteractionEdgeDimensionModel : Serializable {
    var height: Int = 0
    var width: Int = 0
}

class InteractionEdgeQuestionModel : Serializable {
    var choices: List<InteractionEdgeQuestionChoiceModel>? = null
    var pause_video: Int = 0
    var type: Int = 0
}

class InteractionEdgeQuestionChoiceModel : Serializable {
    var cid: Long = 0
    var id: Long = 0
    var x: Int = 0
    var y: Int = 0
    var native_action: String? = ""
    var condition: String? = ""
    var option: String? = ""
}
