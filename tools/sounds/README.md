# 소리와 음악 만들기

모드의 소리와 음악을 코드로 만듭니다(결정 0083). 녹음한 것도, 남의 소리 파일도, 마인크래프트의 소리도 쓰지 않습니다. 결과는 `src/main/resources/assets/rpgmod/sounds/`에 들어가며 손으로 고치지 않습니다.

```
pip install numpy scipy                          # ffmpeg도 있어야 합니다
python3 tools/sounds/build.py                    # 모두 (약 15초)
python3 tools/sounds/build.py combat/guard       # 하나만
python3 tools/sounds/build.py --check            # 만들지 않고 지금 파일의 크기, 채널, 되도는 이음매만 보기
```

- `synth.py`는 재료(바람, 쇠의 울림, 현, 목관, 북, 방의 울림), `effects.py`는 효과음, `music.py`는 음악과 완료 가락입니다. 음악은 악보를 적듯이 음과 길이로 적습니다.
- 하나만 다시 만들어도 다른 소리는 달라지지 않습니다. 다만 제작자가 견본으로 들은 14개는 난수를 함께 써서 언제나 같이 만듭니다(`build.py chosen`).
- 크기는 파일에 들어 있습니다. `build.py`의 숫자(dB)를 바꾸면 되고, 게임 코드에서는 크기 1로 냅니다(무리 속의 평범한 예고, 버튼처럼 작아야 하는 것만 더 작게). 옆에 게임의 소리 크기를 적어 두었습니다.
- 어디에서나 똑같이 들려야 하는 것(음악, 완료 가락)만 두 채널입니다. 게임은 두 채널 소리를 멀고 가까운 것 없이 들려줍니다.
- 자주 나는 소리는 여러 벌을 만듭니다. 한 벌을 더하려면 `build.py`에 이름을 한 줄 더하고 `assets/rpgmod/sounds.json`의 그 소리에 이름을 넣습니다.
- 새로운 소리는 `core/sound/RpgSounds`에도 한 줄, `sounds.json`에 한 묶음, 자막 두 줄(한국어, 영어)이 더 필요합니다. 빠지면 `SoundFilesTest`가 실패합니다.
- 어느 곳에서 어느 음악이 나는지는 `data/rpgmod/music/<장소>.json`, 보스와 밤 습격은 그 JSON의 `"music"`이 정합니다.

소리를 다른 도구나 사람이 만들어도 같은 파일 이름으로 덮어쓰면 코드를 고치지 않고 바뀝니다.
