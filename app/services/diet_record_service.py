"""
饮食记录服务 - 从 food_service.py 拆分

职责：饮食记录的增删改查（CRUD）
"""
from collections import defaultdict
from datetime import date, datetime
from typing import Optional

from fastapi import HTTPException
from sqlalchemy.orm import Session

from app.crud import diet_record_crud, user_crud
from app.db_models.diet_record import DietRecord
from app.models.food import (
    AddDietRecordRequest,
    UpdateDietRecordRequest,
    DietRecordsByDateResponse,
    ApiResponse,
)


def add_diet_record(db: Session, request: AddDietRecordRequest) -> ApiResponse:
    try:
        user = user_crud.get_user_by_id(db, request.userId)
        if not user:
            raise HTTPException(status_code=404, detail="用户不存在")

        meal_type_map = {
            "早餐": "breakfast",
            "午餐": "lunch",
            "晚餐": "dinner",
            "加餐": "snack",
            "breakfast": "breakfast",
            "lunch": "lunch",
            "dinner": "dinner",
            "snack": "snack",
        }
        meal_type = meal_type_map.get(request.mealType, request.mealType)

        try:
            record_date = datetime.strptime(request.recordDate, "%Y-%m-%d").date()
        except ValueError:
            raise HTTPException(
                status_code=400, detail="日期格式错误，请使用 YYYY-MM-DD 格式"
            )

        diet_record = DietRecord(
            user_id=request.userId,
            food_name=request.foodName,
            calories=request.calories,
            protein=request.protein,
            fat=request.fat,
            carbs=request.carbs,
            meal_type=meal_type,
            record_date=record_date,
        )

        diet_record_crud.create_diet_record(db, diet_record)

        return ApiResponse(code=200, message="记录成功", data=None)

    except HTTPException:
        raise
    except Exception as e:
        db.rollback()
        raise HTTPException(status_code=500, detail=f"添加记录失败: {str(e)}")


def get_diet_records(db: Session, user_id: int) -> DietRecordsByDateResponse:
    try:
        records = diet_record_crud.get_diet_records_by_user(db, user_id)

        records_by_date = defaultdict(list)
        for record in records:
            date_str = record.record_date.strftime("%Y-%m-%d")
            records_by_date[date_str].append(
                {
                    "id": record.id,
                    "userId": record.user_id,
                    "foodName": record.food_name,
                    "calories": record.calories,
                    "protein": record.protein or 0.0,
                    "fat": record.fat or 0.0,
                    "carbs": record.carbs or 0.0,
                    "mealType": record.meal_type or "",
                    "recordDate": date_str,
                    "createdAt": record.created_at.strftime("%Y-%m-%dT%H:%M:%S")
                    if record.created_at
                    else "",
                }
            )

        result = dict(sorted(records_by_date.items(), reverse=True))

        return DietRecordsByDateResponse(code=200, message="获取成功", data=result)

    except Exception as e:
        raise HTTPException(status_code=500, detail=f"获取失败: {str(e)}")


def get_today_diet_records(db: Session, user_id: int) -> DietRecordsByDateResponse:
    try:
        today = date.today()
        records = diet_record_crud.get_diet_records_by_user_and_date(
            db, user_id, today
        )

        records_list = [
            {
                "id": record.id,
                "userId": record.user_id,
                "foodName": record.food_name,
                "calories": record.calories,
                "protein": record.protein or 0.0,
                "fat": record.fat or 0.0,
                "carbs": record.carbs or 0.0,
                "mealType": record.meal_type or "",
                "recordDate": record.record_date.strftime("%Y-%m-%d"),
                "createdAt": record.created_at.strftime("%Y-%m-%dT%H:%M:%S")
                if record.created_at
                else "",
            }
            for record in records
        ]

        date_str = today.strftime("%Y-%m-%d")
        result = {date_str: records_list}

        return DietRecordsByDateResponse(code=200, message="获取成功", data=result)

    except Exception as e:
        raise HTTPException(status_code=500, detail=f"获取失败: {str(e)}")


def update_diet_record(
    db: Session, record_id: int, request: UpdateDietRecordRequest
) -> ApiResponse:
    try:
        record = diet_record_crud.get_diet_record_by_id(db, record_id)
        if not record:
            raise HTTPException(
                status_code=404, detail=f"饮食记录不存在，record_id: {record_id}"
            )

        if record.user_id != request.userId:
            raise HTTPException(status_code=403, detail="无权操作此记录，只能修改自己的饮食记录")

        if request.foodName is not None:
            record.food_name = request.foodName
        if request.calories is not None:
            record.calories = request.calories
        if request.protein is not None:
            record.protein = request.protein
        if request.fat is not None:
            record.fat = request.fat
        if request.carbs is not None:
            record.carbs = request.carbs
        if request.mealType is not None:
            meal_type_map = {
                "早餐": "breakfast",
                "午餐": "lunch",
                "晚餐": "dinner",
                "加餐": "snack",
                "breakfast": "breakfast",
                "lunch": "lunch",
                "dinner": "dinner",
                "snack": "snack",
            }
            record.meal_type = meal_type_map.get(request.mealType, request.mealType)
        if request.recordDate is not None:
            try:
                record.record_date = datetime.strptime(
                    request.recordDate, "%Y-%m-%d"
                ).date()
            except ValueError:
                raise HTTPException(
                    status_code=400, detail="日期格式错误，请使用 YYYY-MM-DD 格式"
                )

        diet_record_crud.save_diet_record(db, record)

        return ApiResponse(
            code=200,
            message="更新成功",
            data={
                "id": record.id,
                "foodName": record.food_name,
                "calories": record.calories,
                "protein": record.protein or 0.0,
                "fat": record.fat or 0.0,
                "carbs": record.carbs or 0.0,
                "mealType": record.meal_type or "",
                "recordDate": record.record_date.strftime("%Y-%m-%d"),
            },
        )

    except HTTPException:
        raise
    except Exception as e:
        db.rollback()
        raise HTTPException(status_code=500, detail=f"更新失败: {str(e)}")


def delete_diet_record(db: Session, record_id: int, user_id: int) -> ApiResponse:
    try:
        record = diet_record_crud.get_diet_record_by_id(db, record_id)
        if not record:
            raise HTTPException(
                status_code=404, detail=f"饮食记录不存在，record_id: {record_id}"
            )

        if record.user_id != user_id:
            raise HTTPException(status_code=403, detail="无权操作此记录，只能删除自己的饮食记录")

        diet_record_crud.delete_diet_record(db, record)

        return ApiResponse(code=200, message="删除成功", data=None)

    except HTTPException:
        raise
    except Exception as e:
        db.rollback()
        raise HTTPException(status_code=500, detail=f"删除失败: {str(e)}")
