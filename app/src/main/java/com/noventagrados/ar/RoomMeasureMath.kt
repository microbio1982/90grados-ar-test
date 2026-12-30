package com.noventagrados.ar

import kotlin.math.abs
import kotlin.math.sqrt

data class Point3D(val x: Float, val y: Float, val z: Float)

data class OpeningRect(val type: String, val width: Double, val height: Double) {
    val area: Double get() = width * height
}

data class RoomSummary(
    val floorAreaM2: Double,
    val ceilingAreaM2: Double,
    val perimeterM: Double,
    val heightM: Double,
    val grossWallAreaM2: Double,
    val openingsAreaM2: Double,
    val netWallAreaM2: Double,
    val openingsCount: Int
)

object RoomMeasureMath {

    fun distance(a: Point3D, b: Point3D): Double {
        val dx = (a.x - b.x).toDouble()
        val dy = (a.y - b.y).toDouble()
        val dz = (a.z - b.z).toDouble()
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun horizontalDistance(a: Point3D, b: Point3D): Double {
        val dx = (a.x - b.x).toDouble()
        val dz = (a.z - b.z).toDouble()
        return sqrt(dx * dx + dz * dz)
    }

    fun calculateFloorArea(corners: List<Point3D>): Double {
        if (corners.size < 3) return 0.0
        var sum = 0.0
        for (i in corners.indices) {
            val j = (i + 1) % corners.size
            sum += (corners[i].x.toDouble() * corners[j].z.toDouble()) -
                   (corners[j].x.toDouble() * corners[i].z.toDouble())
        }
        return abs(sum) / 2.0
    }

    fun calculatePerimeter(corners: List<Point3D>): Double {
        if (corners.size < 2) return 0.0
        var p = 0.0
        for (i in corners.indices) {
            val j = (i + 1) % corners.size
            p += horizontalDistance(corners[i], corners[j])
        }
        return p
    }

    fun buildOpening(type: String, p1: Point3D, p2: Point3D): OpeningRect {
        val width = horizontalDistance(p1, p2)
        val height = abs(p1.y - p2.y).toDouble()
        return OpeningRect(type = type, width = width, height = height)
    }

    fun buildSummary(
        corners: List<Point3D>,
        heightM: Double,
        openings: List<OpeningRect>
    ): RoomSummary {
        val floor = calculateFloorArea(corners)
        val perimeter = calculatePerimeter(corners)
        val grossWalls = perimeter * heightM
        val openingsArea = openings.sumOf { it.area }
        val netWalls = (grossWalls - openingsArea).coerceAtLeast(0.0)
        return RoomSummary(
            floorAreaM2 = floor,
            ceilingAreaM2 = floor,
            perimeterM = perimeter,
            heightM = heightM,
            grossWallAreaM2 = grossWalls,
            openingsAreaM2 = openingsArea,
            netWallAreaM2 = netWalls,
            openingsCount = openings.size
        )
    }
}
