package com.github.zero9178.mlirods.language.values

import com.github.zero9178.mlirods.language.generated.psi.TableGenClassInstantiationValueNode
import com.github.zero9178.mlirods.language.generated.psi.TableGenDefStatement
import com.github.zero9178.mlirods.language.psi.TableGenTypedElement
import com.github.zero9178.mlirods.language.psi.impl.TableGenEvaluationContext
import com.github.zero9178.mlirods.language.types.*
import com.github.zero9178.mlirods.model.TableGenCompilationContext

/**
 * Base class for all possible TableGen values.
 */
sealed interface TableGenValue {
    /**
     * Returns the type of the value.
     */
    val type: TableGenType

    /**
     * Returns the value a location of type [type] holds once assigned this value, or an unknown value if TableGen does
     * not allow the assignment due to the value not fitting.
     *
     * Only affects integers assigned to a 'bits<n>' or 'bit', including the ones within lists. The bits are read back
     * as an unsigned integer, making negative ones positive.
     */
    fun convertedTo(type: TableGenType): TableGenValue = this
}

/**
 * A 64-bit integer value as can be obtained by an integer token.
 */
data class TableGenIntegerValue(val value: Long) : TableGenValue {
    override val type: TableGenIntType
        get() = TableGenIntType

    override fun convertedTo(type: TableGenType): TableGenValue {
        // Unlike a 'bits<1>', a 'bit' cannot be assigned -1.
        if (type is TableGenBitType) return if (value in 0L..1L) this else TableGenUnknownValue
        if (type !is TableGenBitsType) return this
        // Without knowing the number of bits, only the value of integers that are not negative is known.
        val numberOfBits = type.numberOfBits ?: return if (value < 0) TableGenUnknownValue else this
        if (numberOfBits !in 1L until Long.SIZE_BITS) return this

        val shift = numberOfBits.toInt()
        return when {
            // Fits as an unsigned integer: no bits are set beyond the lowest 'n'.
            value shr shift == 0L -> this
            // Negative and fits as a signed integer, i.e. is at least -2^(n-1): all bits from the sign bit of the
            // 'bits<n>' upwards are set. Keeping only the lowest 'n' bits reads them as unsigned, e.g. -1 as 255 for a
            // 'bits<8>'.
            value shr (shift - 1) == -1L -> TableGenIntegerValue(value and ((1L shl shift) - 1))
            // TableGen does not allow assigning integers that do not fit.
            else -> TableGenUnknownValue
        }
    }
}

/**
 * A string value.
 */
data class TableGenStringValue(val value: String) : TableGenValue {
    override val type: TableGenStringType
        get() = TableGenStringType
}

/**
 * A list of [elements], all of which can be used as [elementType].
 */
data class TableGenListValue(val elements: List<TableGenValue>, val elementType: TableGenType) : TableGenValue {
    override val type: TableGenListType
        get() = TableGenListType(elementType)

    override fun convertedTo(type: TableGenType): TableGenValue {
        // Like in TableGen, a list that is of the type already is left as is, even if it has negative elements.
        if (type !is TableGenListType || !type.holdsBits() || elementType == type.elementType) return this
        return TableGenListValue(elements.map { it.convertedTo(type.elementType) }, type.elementType)
    }
}

/**
 * Returns whether this is a 'bits<n>' or 'bit', or a list ultimately containing these.
 */
private tailrec fun TableGenType.holdsBits(): Boolean = when (this) {
    is TableGenListType -> elementType.holdsBits()
    else -> this is TableGenBitsType || this is TableGenBitType
}

/**
 * [TableGenValue.convertedTo] the type of [location] within [context], which is only determined if it may matter.
 */
internal suspend fun TableGenValue.convertedToTypeOf(
    location: TableGenTypedElement?, context: TableGenCompilationContext,
): TableGenValue {
    if (location == null || this !is TableGenListValue && this !is TableGenIntegerValue) return this
    return convertedTo(location.type(context))
}

/**
 * A record, exposing its fields for further evaluation. Either a 'def' or the anonymous record created by a class
 * instantiation. The fields are evaluated within [myContext], which carries the compilation context the value was
 * produced under.
 */
class TableGenRecordValue private constructor(
    private val myContext: TableGenEvaluationContext,
    override val type: TableGenRecordType,
) : TableGenValue {

    /**
     * The record [defStatement] defines as seen within [compilationContext].
     */
    constructor(defStatement: TableGenDefStatement, compilationContext: TableGenCompilationContext) : this(
        TableGenEvaluationContext(defStatement, compilationContext), TableGenRecordType.create(defStatement)
    )

    /**
     * The anonymous record created by [instantiation] when evaluated in [context].
     */
    constructor(instantiation: TableGenClassInstantiationValueNode, context: TableGenEvaluationContext) : this(
        TableGenEvaluationContext(instantiation, context), TableGenRecordType.create(instantiation)
    )

    /**
     * Lazily evaluates the fields of the referenced record within its own context.
     */
    inner class FieldValueMap {
        suspend operator fun get(name: String): TableGenValue = myContext.evaluateFieldInContext(myContext, name)
    }

    val fields: FieldValueMap
        get() = FieldValueMap()
}

/**
 * The `?` value, representing an uninitialized ("undef") value.
 */
object TableGenUndefValue : TableGenValue {
    override val type: TableGenUndefType
        get() = TableGenUndefType
}

/**
 * Class representing an unknown value due to e.g. erroneous code.
 */
object TableGenUnknownValue : TableGenValue {
    override val type: TableGenUnknownType
        get() = TableGenUnknownType
}
