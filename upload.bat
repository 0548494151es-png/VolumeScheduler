@echo off
REM מעלה את הפרויקט ל-GitHub. צריך קודם ליצור ריפו ריק בשם VolumeScheduler
set REPO=0548494151es-png/VolumeScheduler
git init
git add -A
git commit -m "VolumeScheduler"
git branch -M main
git remote remove origin 2>nul
git remote add origin https://github.com/%REPO%.git
git push -u origin main
pause
