from fastapi import Depends, FastAPI, HTTPException, Header
from fastapi.middleware.cors import CORSMiddleware
from sqlalchemy import text
from sqlalchemy.orm import Session
from .database import Base, engine, get_db
from . import models, schemas
from .auth import create_access_token, decode_token, hash_password, verify_password

app = FastAPI(title="HomeCare API")
Base.metadata.create_all(bind=engine)
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


ADMIN_EMAIL = "admin@homecare.test"
ADMIN_PASSWORD = "password"


def ensure_sqlite_columns() -> None:
    columns = {
        "availability_status": "VARCHAR DEFAULT 'Available' NOT NULL",
        "rooms_available": "INTEGER DEFAULT 0 NOT NULL",
        "total_rooms": "INTEGER DEFAULT 0 NOT NULL",
        "care_type": "VARCHAR DEFAULT 'Residential Care' NOT NULL",
        "rating": "FLOAT DEFAULT 4.5 NOT NULL",
        "is_rejected": "BOOLEAN DEFAULT 0 NOT NULL",
    }
    with engine.begin() as conn:
        existing = {row[1] for row in conn.execute(text("PRAGMA table_info(care_homes)"))}
        for name, ddl in columns.items():
            if name not in existing:
                conn.execute(text(f"ALTER TABLE care_homes ADD COLUMN {name} {ddl}"))


def seed_admin() -> None:
    db = next(get_db())
    try:
        legacy_users = db.query(models.User).filter(
            models.User.email.in_(["seeker@homecare.test", "provider@homecare.test"])
        ).all()
        for legacy in legacy_users:
            legacy_home_ids = [home.id for home in db.query(models.CareHome).filter(models.CareHome.owner_id == legacy.id).all()]
            if legacy_home_ids:
                db.query(models.Enquiry).filter(models.Enquiry.home_id.in_(legacy_home_ids)).delete(synchronize_session=False)
                db.query(models.Booking).filter(models.Booking.home_id.in_(legacy_home_ids)).delete(synchronize_session=False)
                db.query(models.CareHome).filter(models.CareHome.id.in_(legacy_home_ids)).delete(synchronize_session=False)
            db.query(models.Enquiry).filter(models.Enquiry.user_id == legacy.id).delete(synchronize_session=False)
            db.query(models.Booking).filter(models.Booking.user_id == legacy.id).delete(synchronize_session=False)
            db.delete(legacy)

        admin = db.query(models.User).filter(models.User.email == ADMIN_EMAIL).first()
        if not admin:
            db.add(
                models.User(
                    name="Admin User",
                    email=ADMIN_EMAIL,
                    password_hash=hash_password(ADMIN_PASSWORD),
                    role="admin",
                )
            )
        db.commit()
    finally:
        db.close()


ensure_sqlite_columns()
seed_admin()


def get_current_user(authorization: str = Header(default=""), db: Session = Depends(get_db)):
    if not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing token")
    payload = decode_token(authorization.replace("Bearer ", ""))
    if not payload:
        raise HTTPException(status_code=401, detail="Invalid token")
    user = db.query(models.User).filter(models.User.id == int(payload["sub"])).first()
    if not user:
        raise HTTPException(status_code=401, detail="User not found")
    return user

@app.get("/me")
def me(user=Depends(get_current_user)):
    return {"id": user.id, "name": user.name, "email": user.email, "role": user.role}

@app.post("/auth/signup", response_model=schemas.AuthResponse)
def signup(req: schemas.SignupRequest, db: Session = Depends(get_db)):
    if req.role not in ["old_person", "provider"]:
        raise HTTPException(status_code=400, detail="Register as old_person or provider")
    if db.query(models.User).filter(models.User.email == req.email).first():
        raise HTTPException(status_code=400, detail="Email already exists")
    user = models.User(name=req.name, email=req.email, password_hash=hash_password(req.password), role=req.role)
    db.add(user)
    db.commit()
    db.refresh(user)
    token = create_access_token({"sub": str(user.id), "role": user.role})
    return schemas.AuthResponse(token=token, user_id=user.id, role=user.role)

@app.post("/auth/login", response_model=schemas.AuthResponse)
def login(req: schemas.LoginRequest, db: Session = Depends(get_db)):
    user = db.query(models.User).filter(models.User.email == req.email).first()
    if not user or not verify_password(req.password, user.password_hash):
        raise HTTPException(status_code=401, detail="Invalid credentials")
    token = create_access_token({"sub": str(user.id), "role": user.role})
    return schemas.AuthResponse(token=token, user_id=user.id, role=user.role)

@app.post("/homes", response_model=schemas.HomeResponse)
def create_home(req: schemas.HomeCreate, user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "provider":
        raise HTTPException(status_code=403, detail="Only providers can list homes")
    home = models.CareHome(owner_id=user.id, is_approved=False, **req.model_dump())
    db.add(home)
    db.commit()
    db.refresh(home)
    return home

@app.get("/homes", response_model=list[schemas.HomeResponse])
def list_homes(city: str | None = None, min_price: float | None = None, max_price: float | None = None, db: Session = Depends(get_db)):
    q = db.query(models.CareHome).filter(models.CareHome.is_approved == True)
    if city:
        q = q.filter(models.CareHome.city.ilike(f"%{city}%"))
    if min_price is not None:
        q = q.filter(models.CareHome.price_per_month >= min_price)
    if max_price is not None:
        q = q.filter(models.CareHome.price_per_month <= max_price)
    return q.all()

@app.get("/provider/homes", response_model=list[schemas.HomeResponse])
def provider_homes(user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "provider":
        raise HTTPException(status_code=403, detail="Provider only")
    return db.query(models.CareHome).filter(models.CareHome.owner_id == user.id).all()

@app.get("/admin/homes/pending", response_model=list[schemas.HomeResponse])
def pending_homes(user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "admin":
        raise HTTPException(status_code=403, detail="Admin only")
    return db.query(models.CareHome).filter(
        models.CareHome.is_approved == False,
        models.CareHome.is_rejected == False,
    ).all()

@app.patch("/admin/homes/{home_id}", response_model=schemas.HomeResponse)
def approve_home(home_id: int, req: schemas.HomeApprove, user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "admin":
        raise HTTPException(status_code=403, detail="Admin only")
    home = db.query(models.CareHome).filter(models.CareHome.id == home_id).first()
    if not home:
        raise HTTPException(status_code=404, detail="Not found")
    home.is_approved = req.is_approved
    home.is_rejected = not req.is_approved
    db.commit()
    db.refresh(home)
    return home

@app.get("/admin/stats")
def admin_stats(user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "admin":
        raise HTTPException(status_code=403, detail="Admin only")
    pending = db.query(models.CareHome).filter(
        models.CareHome.is_approved == False,
        models.CareHome.is_rejected == False,
    ).count()
    approved = db.query(models.CareHome).filter(models.CareHome.is_approved == True).count()
    rejected = db.query(models.CareHome).filter(models.CareHome.is_rejected == True).count()
    providers = db.query(models.User).filter(models.User.role == "provider").count()
    enquiries = db.query(models.Enquiry).count()
    return {"pending": pending, "approved": approved, "rejected": rejected, "providers": providers, "enquiries": enquiries}

@app.get("/admin/providers", response_model=list[schemas.UserResponse])
def admin_providers(user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "admin":
        raise HTTPException(status_code=403, detail="Admin only")
    return db.query(models.User).filter(models.User.role == "provider").all()


@app.post("/enquiries", response_model=schemas.EnquiryResponse)
def create_enquiry(req: schemas.EnquiryCreate, user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "old_person":
        raise HTTPException(status_code=403, detail="Only old-person users can send enquiries")
    home = db.query(models.CareHome).filter(models.CareHome.id == req.home_id, models.CareHome.is_approved == True).first()
    if not home:
        raise HTTPException(status_code=404, detail="Home not found")
    enquiry = models.Enquiry(user_id=user.id, home_id=req.home_id, message=req.message)
    db.add(enquiry)
    db.commit()
    db.refresh(enquiry)
    return enquiry

@app.get("/enquiries", response_model=list[schemas.EnquiryResponse])
def list_enquiries(user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role == "provider":
        return db.query(models.Enquiry).join(models.CareHome, models.CareHome.id == models.Enquiry.home_id).filter(models.CareHome.owner_id == user.id).all()
    return db.query(models.Enquiry).filter(models.Enquiry.user_id == user.id).all()


@app.post("/bookings", response_model=schemas.BookingResponse)
def create_booking(req: schemas.BookingCreate, user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "old_person":
        raise HTTPException(status_code=403, detail="Only old-person users can request care")
    home = db.query(models.CareHome).filter(models.CareHome.id == req.home_id, models.CareHome.is_approved == True).first()
    if not home:
        raise HTTPException(status_code=404, detail="Home not found")
    booking = models.Booking(user_id=user.id, home_id=req.home_id, notes=req.notes, status="requested")
    db.add(booking)
    db.commit()
    db.refresh(booking)
    return booking

@app.get("/bookings", response_model=list[schemas.BookingResponse])
def list_bookings(user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role == "provider":
        return db.query(models.Booking).join(models.CareHome, models.CareHome.id == models.Booking.home_id).filter(models.CareHome.owner_id == user.id).all()
    return db.query(models.Booking).filter(models.Booking.user_id == user.id).all()
