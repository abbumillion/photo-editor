LIB_NAME=libimageproc.so
SRC=imageproc.cpp
DEC_SRC=raw_decoder.cpp
CXX=g++
CXXFLAGS=-O3 -fPIC -march=native -std=c++17
LDFLAGS=-shared

all: $(LIB_NAME) rawdecode

$(LIB_NAME): $(SRC)
	$(CXX) $(CXXFLAGS) $(LDFLAGS) -o $@ $^

rawdecode: $(DEC_SRC)
	$(CXX) $(CXXFLAGS) -o rawdecode $(DEC_SRC) -lraw -lm

clean:
	rm -f $(LIB_NAME) rawdecode
