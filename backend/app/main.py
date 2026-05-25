from fastapi import Depends, FastAPI, HTTPException, Header
from sqlalchemy.orm import Session
from .database import Base, engine, get_db
from . import models, schemas
from .auth import create_access_token, decode_token, hash_password, verify_password

app = FastAPI(title="HomeCare API")
Base.metadata.create_all(bind=engine)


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

@app.post("/auth/signup", response_model=schemas.AuthResponse)
def signup(req: schemas.SignupRequest, db: Session = Depends(get_db)):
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
    if user.role not in ["provider", "admin"]:
        raise HTTPException(status_code=403, detail="Only providers can list homes")
    home = models.CareHome(owner_id=user.id, **req.model_dump())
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

@app.get("/admin/homes/pending", response_model=list[schemas.HomeResponse])
def pending_homes(user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "admin":
        raise HTTPException(status_code=403, detail="Admin only")
    return db.query(models.CareHome).filter(models.CareHome.is_approved == False).all()

@app.patch("/admin/homes/{home_id}", response_model=schemas.HomeResponse)
def approve_home(home_id: int, req: schemas.HomeApprove, user=Depends(get_current_user), db: Session = Depends(get_db)):
    if user.role != "admin":
        raise HTTPException(status_code=403, detail="Admin only")
    home = db.query(models.CareHome).filter(models.CareHome.id == home_id).first()
    if not home:
        raise HTTPException(status_code=404, detail="Not found")
    home.is_approved = req.is_approved
    db.commit()
    db.refresh(home)
    return home


@app.post("/enquiries", response_model=schemas.EnquiryResponse)
def create_enquiry(req: schemas.EnquiryCreate, user=Depends(get_current_user), db: Session = Depends(get_db)):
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
